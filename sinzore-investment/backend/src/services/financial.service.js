const { db, initialized, Timestamp } = require('../firebase/admin');
const logger = require('../utils/logger');
const { calculateBuyGoodsToMobileFee } = require('../utils/fees');

class FinancialService {
  calculateBuyGoodsToMobileFee(amount) {
    return calculateBuyGoodsToMobileFee(amount);
  }
  /**
   * Returns default structure for statistics summary document
   */
  getDefaultSummary() {
    return {
      availableTreasuryCash: 0.0,
      outstandingLoans: 0.0,
      totalAssets: 0.0,
      totalContributions: 0.0,
      totalLoanRepayments: 0.0,
      totalLoansDisbursed: 0.0,
      totalInterestEarned: 0.0,
      pendingLoans: 0,
      approvedLoans: 0,
      deniedLoans: 0,
      clearedLoans: 0,
      totalMembers: 0,
      lastUpdated: Timestamp.now(),
    };
  }

  /**
   * Returns default structure for member financial profile
   */
  getDefaultMemberProfile(memberId, memberName) {
    return {
      memberId,
      memberName: memberName || 'Member',
      totalContributions: 0.0,
      totalLoans: 0.0,
      outstandingBalance: 0.0,
      totalRepaid: 0.0,
      interestPaid: 0.0,
      activeLoanId: null,
      lastActivity: Timestamp.now(),
      createdAt: Timestamp.now(),
      updatedAt: Timestamp.now(),
    };
  }

  /**
   * Helper to format current date and time strings
   */
  getFormattedDateTime() {
    const now = new Date();
    return {
      date: now.toISOString().split('T')[0],
      exactDate: now.toLocaleDateString('en-KE', { year: 'numeric', month: 'long', day: 'numeric' }),
      exactTime: now.toLocaleTimeString('en-KE', { hour: '2-digit', minute: '2-digit', second: '2-digit' }),
    };
  }

  roundCurrency(value) {
    const num = Number(value || 0);
    if (!Number.isFinite(num)) return 0;
    return Math.round((num + Number.EPSILON) * 100) / 100;
  }

  _formatKes(amount) {
    return Number(amount || 0).toLocaleString('en-KE', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2,
    });
  }

  _getReceiptLockRefs(cleanReceipt, cleanRefId) {
    const receiptLockRef = cleanReceipt ? db.collection('processed_receipts').doc(cleanReceipt) : null;
    const refLockRef = (cleanRefId && cleanRefId !== cleanReceipt)
      ? db.collection('processed_receipts').doc(`REF_${cleanRefId}`)
      : null;
    return { receiptLockRef, refLockRef };
  }

  _writeReceiptLocks(transaction, { receiptLockRef, refLockRef, cleanReceipt, cleanRefId, extraFields, amount }) {
    const processedAt = Timestamp.now();
    if (receiptLockRef) {
      transaction.set(receiptLockRef, {
        receiptNumber: cleanReceipt,
        referenceId: cleanRefId || cleanReceipt,
        ...extraFields,
        amount,
        processedAt,
      });
    }
    if (refLockRef) {
      transaction.set(refLockRef, {
        receiptNumber: cleanReceipt,
        referenceId: cleanRefId,
        ...extraFields,
        amount,
        processedAt,
      });
    }
  }

  _computeRepaymentAllocation({
    loan,
    breakdown,
    loanId,
    repaymentId,
    appliedToLoan,
    entryAmount,
    paymentMethod,
    receiptNumber,
    recordedBy,
    nowMs,
    exactDate,
    exactTime,
  }) {
    const {
      principal,
      disbursementFee,
      profitAmount,
      totalRepayment,
      existingRepayments,
      currentRemainingPrincipal,
      currentRemainingProfit,
      currentRemainingFee = 0,
    } = breakdown;

    const feePaid = this.roundCurrency(Math.min(currentRemainingFee, appliedToLoan));
    const profitPaid = this.roundCurrency(
      Math.min(currentRemainingProfit, Math.max(0, appliedToLoan - feePaid))
    );
    const principalPaid = this.roundCurrency(
      Math.min(currentRemainingPrincipal, Math.max(0, appliedToLoan - feePaid - profitPaid))
    );

    let newRemainingFee = this.roundCurrency(Math.max(0, currentRemainingFee - feePaid));
    let newRemainingProfit = this.roundCurrency(Math.max(0, currentRemainingProfit - profitPaid));
    let newRemainingPrincipal = this.roundCurrency(Math.max(0, currentRemainingPrincipal - principalPaid));
    const rawNewBalance = this.roundCurrency(
      Math.max(0, newRemainingPrincipal + newRemainingProfit + newRemainingFee)
    );

    const isLoanCleared = rawNewBalance <= 0.01;
    if (isLoanCleared) {
      newRemainingFee = 0;
      newRemainingProfit = 0;
      newRemainingPrincipal = 0;
    }
    const newBalance = isLoanCleared ? 0 : rawNewBalance;

    const repaymentEntryForLoan = {
      repaymentId,
      loanId,
      amount: entryAmount,
      principalPortion: principalPaid,
      profitPortion: profitPaid,
      feePortion: feePaid,
      paymentMethod,
      receiptNumber,
      transactionId: receiptNumber,
      source: 'Member',
      recordedBy,
      date: nowMs,
      exactDate,
      exactTime,
    };

    const loanUpdates = {
      principalAmount: principal,
      disbursementFee,
      profitAmount,
      interestAmount: profitAmount,
      totalRepayment,
      remainingPrincipal: newRemainingPrincipal,
      remainingProfit: newRemainingProfit,
      remainingInterest: newRemainingProfit,
      remainingFee: newRemainingFee,
      balanceRemaining: newBalance,
      repayments: [...existingRepayments, repaymentEntryForLoan],
      status: isLoanCleared ? 'CLEARED' : loan.status,
      updatedAt: Timestamp.now(),
    };
    if (isLoanCleared) {
      loanUpdates.clearedBy = recordedBy;
      loanUpdates.clearedAt = Timestamp.now();
      loanUpdates.clearedExactDate = exactDate;
      loanUpdates.clearedExactTime = exactTime;
    }

    return {
      feePaid,
      profitPaid,
      principalPaid,
      newRemainingFee,
      newRemainingProfit,
      newRemainingPrincipal,
      newBalance,
      isLoanCleared,
      loanUpdates,
    };
  }

  /**
   * Single Authoritative Treasury Balance Source:
   * `config/global.totalBalance` is authoritative. Falls back to `summary/statistics.availableTreasuryCash`
   * only when `config/global` has not been created or initialized yet.
   */
  resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc) {
    const currentConfig = configDoc && configDoc.exists ? configDoc.data() : {};
    const currentSummary = summaryDoc && summaryDoc.exists ? summaryDoc.data() : this.getDefaultSummary();
    const hasConfigBalance = Boolean(
      configDoc && configDoc.exists &&
      currentConfig.totalBalance !== undefined &&
      currentConfig.totalBalance !== null
    );
    const balance = hasConfigBalance
      ? Number(currentConfig.totalBalance || 0)
      : Number(currentSummary.availableTreasuryCash || 0);
    return {
      balance: this.roundCurrency(balance),
      currentConfig,
      currentSummary,
    };
  }

  /**
   * Resolves loan Principal + Profit (Interest on principal only) + Buy Goods Disbursement Fee
   * consistently for both newly created loans and legacy stored loans.
   */
  resolveLoanBreakdown(loan) {
    const principal = this.roundCurrency(
      Number(loan.principalAmount || loan.amount || loan.loanAmount || 0)
    );
    const rawRate = Number(loan.interestRate);
    const rateDecimal = Number.isFinite(rawRate) && rawRate > 0
      ? (rawRate > 1 ? rawRate / 100 : rawRate)
      : 0.10;

    const disbursementFee = this.roundCurrency(
      Math.max(0, Number(loan.disbursementFee ?? 0))
    );

    const storedProfit = Number(loan.profitAmount ?? loan.interestAmount ?? 0);
    const storedTotal = Number(loan.totalRepayment || 0);
    const profitAmount = storedProfit > 0
      ? this.roundCurrency(storedProfit)
      : (storedTotal > principal + disbursementFee
          ? this.roundCurrency(storedTotal - principal - disbursementFee)
          : this.roundCurrency(principal * rateDecimal));

    const totalRepayment = storedTotal >= principal + disbursementFee && storedTotal > principal
      ? this.roundCurrency(storedTotal)
      : this.roundCurrency(principal + profitAmount + disbursementFee);

    const existingRepayments = Array.isArray(loan.repayments) ? loan.repayments : [];
    const existingPaid = this.roundCurrency(
      existingRepayments.reduce((sum, r) => sum + (Number(r?.amount) || 0), 0)
    );

    const hasExplicitRemainingSplit =
      loan.remainingPrincipal !== undefined && loan.remainingPrincipal !== null &&
      (loan.remainingProfit !== undefined || loan.remainingInterest !== undefined);

    let currentRemainingPrincipal;
    let currentRemainingProfit;
    let currentRemainingFee;
    let currentBalance;

    if (hasExplicitRemainingSplit) {
      currentRemainingPrincipal = this.roundCurrency(Math.max(0, Number(loan.remainingPrincipal || 0)));
      currentRemainingProfit = this.roundCurrency(
        Math.max(0, Number(loan.remainingProfit ?? loan.remainingInterest ?? 0))
      );
      if (loan.remainingFee !== undefined && loan.remainingFee !== null) {
        currentRemainingFee = this.roundCurrency(Math.max(0, Number(loan.remainingFee || 0)));
      } else if (
        loan.balanceRemaining !== undefined &&
        loan.balanceRemaining !== null &&
        Number(loan.balanceRemaining) > currentRemainingPrincipal + currentRemainingProfit + 0.01
      ) {
        currentRemainingFee = this.roundCurrency(
          Math.max(0, Number(loan.balanceRemaining) - currentRemainingPrincipal - currentRemainingProfit)
        );
      } else {
        currentRemainingFee = 0;
      }

      const splitSum = this.roundCurrency(
        currentRemainingPrincipal + currentRemainingProfit + currentRemainingFee
      );
      currentBalance = loan.balanceRemaining !== undefined && loan.balanceRemaining !== null
        ? this.roundCurrency(Math.max(0, Number(loan.balanceRemaining)))
        : splitSum;

      if (Math.abs(currentBalance - splitSum) > 0.01) {
        currentBalance = splitSum;
      }
    } else {
      currentBalance = loan.balanceRemaining !== undefined && loan.balanceRemaining !== null
        ? this.roundCurrency(Math.max(0, Number(loan.balanceRemaining)))
        : this.roundCurrency(Math.max(0, totalRepayment - existingPaid));

      const paidAgainstTotal = this.roundCurrency(Math.max(0, totalRepayment - currentBalance));
      currentRemainingFee = this.roundCurrency(Math.max(0, disbursementFee - paidAgainstTotal));
      const paidAfterFee = this.roundCurrency(Math.max(0, paidAgainstTotal - disbursementFee));
      currentRemainingProfit = this.roundCurrency(Math.max(0, profitAmount - paidAfterFee));
      currentRemainingPrincipal = this.roundCurrency(
        Math.max(0, currentBalance - currentRemainingFee - currentRemainingProfit)
      );
    }

    return {
      principal,
      disbursementFee,
      profitAmount,
      totalRepayment,
      existingRepayments,
      existingPaid,
      currentRemainingPrincipal,
      currentRemainingProfit,
      currentRemainingFee,
      currentBalance,
    };
  }

  /**
   * Resolves a loan's creation/approval timestamp in milliseconds for FIFO ordering (oldest first).
   */
  getLoanTimestampMs(loan) {
    const candidates = [
      loan?.createdAt,
      loan?.appliedAt,
      loan?.dateSubmitted,
      loan?.approvedAt,
      loan?.disbursedAt,
    ];
    for (const val of candidates) {
      if (val === undefined || val === null) continue;
      if (typeof val === 'number' && Number.isFinite(val) && val > 0) return val;
      if (val instanceof Date && !Number.isNaN(val.getTime())) return val.getTime();
      if (typeof val.toMillis === 'function') return val.toMillis();
      if (typeof val.seconds === 'number') return val.seconds * 1000;
      if (typeof val._seconds === 'number') return val._seconds * 1000;
      if (typeof val === 'string') {
        const parsed = Date.parse(val);
        if (!Number.isNaN(parsed) && parsed > 0) return parsed;
      }
    }
    return Number.MAX_SAFE_INTEGER;
  }

  /**
   * 1. Initialize Treasury Balance
   */
  async initializeTreasuryBalance({ amount, performedBy = 'ADMIN' }) {
    const initialAmount = this.roundCurrency(Number(amount));
    if (isNaN(initialAmount) || initialAmount < 0) {
      throw new Error('Initial treasury amount must be a non-negative number');
    }

    logger.info(`[FINANCIAL CORE] Initializing Treasury Balance: Ksh ${initialAmount}`);

    if (!initialized || !db) {
      logger.warn('[FINANCIAL CORE] Dev Mode: Simulated Treasury Initialization');
      return { success: true, availableTreasuryCash: initialAmount, totalBalance: initialAmount };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');
        const [summaryDoc, configDoc] = await Promise.all([
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);

        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);
        const after = initialAmount;
        const nowMs = Date.now();

        currentSummary.availableTreasuryCash = after;
        currentSummary.totalAssets = this.roundCurrency(after + Number(currentSummary.outstandingLoans || 0));
        currentSummary.lastUpdated = Timestamp.now();

        transaction.set(summaryRef, currentSummary, { merge: true });
        transaction.set(configRef, {
          totalBalance: after,
          totalExpectedBalance: this.roundCurrency(after + Number(currentConfig.activeLoans || 0)),
          lastUpdated: nowMs,
        }, { merge: true });

        // Ledger entry
        const ledgerRef = db.collection('ledger').doc();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: 'INITIALIZE_TREASURY',
          memberId: 'SYSTEM',
          memberName: 'System Treasury',
          performedBy,
          amount: initialAmount,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
          receiptNumber: `INIT_${Date.now()}`,
          paymentMethod: 'SYSTEM_SETTLEMENT',
          referenceId: 'INIT_TREASURY_REF',
          notes: 'Initial treasury balance setup',
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        // Audit Log
        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'INITIALIZE_TREASURY',
          performedBy,
          targetMember: 'SYSTEM',
          targetDocument: 'config/global',
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: { initialAmount, before, after },
        });

        return { success: true, availableTreasuryCash: after, totalBalance: after };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] initializeTreasuryBalance failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 2. Record Contribution / Manual Contribution
   */
  async recordContribution({
    memberId,
    memberName,
    amount,
    paymentMethod = 'MPESA',
    receiptNumber = '',
    referenceId = '',
    phoneNumber = '',
    notes = 'Investment Contribution',
    performedBy = 'MEMBER',
    isManual = false,
  }) {
    const numericAmount = Number(amount);
    if (!numericAmount || numericAmount <= 0) {
      throw new Error('Contribution amount must be a positive number');
    }

    if (!memberId) {
      throw new Error('Valid Member ID is required for recording contribution');
    }

    const cleanReceipt = (receiptNumber || referenceId || '').trim();
    const cleanRefId = (referenceId || '').trim();

    logger.info(`[FINANCIAL CORE] Recording ${isManual ? 'Manual ' : ''}Contribution: ${memberName} (${memberId}), Amount: Ksh ${numericAmount}`);

    if (!initialized || !db) {
      return { success: true, contributionId: `CT_${Date.now()}`, amount: numericAmount };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        // --- ALL READS FIRST (Firestore requires all reads before any writes) ---
        const { receiptLockRef, refLockRef } = this._getReceiptLockRefs(cleanReceipt, cleanRefId);

        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');
        const memberProfileRef = db.collection('member_profiles').doc(memberId);

        const [receiptLockDoc, refLockDoc, summaryDoc, configDoc, memberProfileDoc] = await Promise.all([
          receiptLockRef ? transaction.get(receiptLockRef) : Promise.resolve(null),
          refLockRef ? transaction.get(refLockRef) : Promise.resolve(null),
          transaction.get(summaryRef),
          transaction.get(configRef),
          transaction.get(memberProfileRef),
        ]);

        if (receiptLockDoc && receiptLockDoc.exists) {
          throw new Error(`Duplicate transaction or receipt number detected: ${cleanReceipt}`);
        }
        if (refLockDoc && refLockDoc.exists) {
          throw new Error(`Duplicate transaction reference detected: ${cleanRefId}`);
        }

        // --- COMPUTE UPDATES (Authoritative balance from config/global.totalBalance) ---
        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);
        const after = this.roundCurrency(before + numericAmount);

        currentSummary.availableTreasuryCash = after;
        currentSummary.totalContributions = this.roundCurrency(Number(currentSummary.totalContributions || 0) + numericAmount);
        currentSummary.totalAssets = this.roundCurrency(after + Number(currentSummary.outstandingLoans || 0));
        currentSummary.lastUpdated = Timestamp.now();

        const configTotalContrib = this.roundCurrency(Number(currentConfig.totalContributions || 0) + numericAmount);
        const configActiveLoans = this.roundCurrency(Number(currentConfig.activeLoans || 0));

        let profile = memberProfileDoc.exists
          ? memberProfileDoc.data()
          : this.getDefaultMemberProfile(memberId, memberName);

        profile.memberName = memberName || profile.memberName;
        profile.totalContributions = this.roundCurrency((profile.totalContributions || 0) + numericAmount);
        profile.lastActivity = Timestamp.now();
        profile.updatedAt = Timestamp.now();

        const contributionRef = db.collection('contributions').doc();
        const transactionType = isManual ? 'MANUAL_CONTRIBUTION' : 'CONTRIBUTION';
        const finalReceipt = cleanReceipt || contributionRef.id;
        const nowMs = Date.now();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();

        // --- ALL WRITES AFTER READS ---
        this._writeReceiptLocks(transaction, {
          receiptLockRef,
          refLockRef,
          cleanReceipt,
          cleanRefId,
          extraFields: { memberId },
          amount: numericAmount,
        });

        transaction.set(summaryRef, currentSummary, { merge: true });

        transaction.set(configRef, {
          totalBalance: after,
          totalContributions: configTotalContrib,
          totalExpectedBalance: this.roundCurrency(after + configActiveLoans),
          lastUpdated: nowMs,
        }, { merge: true });

        transaction.set(memberProfileRef, profile, { merge: true });

        transaction.set(contributionRef, {
          id: contributionRef.id,
          contributionId: contributionRef.id,
          userId: memberId,
          userName: profile.memberName,
          memberId,
          memberName: profile.memberName,
          amount: numericAmount,
          date: nowMs,
          source: isManual ? 'treasurer' : 'member',
          mpesaReceiptNumber: finalReceipt,
          contributorUid: memberId,
          contributorFullName: profile.memberName,
          contributorPhoneNumber: phoneNumber || '',
          paymentMethod,
          receiptNumber: finalReceipt,
          referenceId: referenceId || finalReceipt,
          notes,
          performedBy,
          isManual: Boolean(isManual),
          dateContributed: Timestamp.now(),
          createdAt: Timestamp.now(),
        });

        const ledgerRef = db.collection('ledger').doc();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: isManual ? 'Manual Contribution' : 'Contribution',
          relatedDocumentId: contributionRef.id,
          memberId,
          memberName: profile.memberName,
          performedBy,
          amount: numericAmount,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
          receiptNumber: finalReceipt,
          paymentMethod,
          referenceId: referenceId || finalReceipt,
          source: isManual ? 'Treasurer' : 'Member',
          notes,
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        const activityRef = db.collection('activities').doc();
        transaction.set(activityRef, {
          id: activityRef.id,
          userId: memberId,
          userName: profile.memberName,
          activityType: 'Contribution Payment',
          amount: numericAmount,
          details: `Contribution of KES ${this._formatKes(numericAmount)} confirmed (Receipt: ${finalReceipt})`,
          timestamp: nowMs,
          dateStr: exactDate,
          isTreasuryAction: false,
        });

        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: transactionType,
          performedBy,
          targetMember: memberId,
          targetDocument: `contributions/${contributionRef.id}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: { amount: numericAmount, receiptNumber: finalReceipt },
        });

        return {
          success: true,
          contributionId: contributionRef.id,
          receiptNumber: finalReceipt,
          amount: numericAmount,
          treasuryBalanceAfter: after,
          memberTotalContributions: profile.totalContributions,
        };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] recordContribution failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 3. Apply for Loan (Member)
   */
  async applyLoan({
    memberId,
    memberName,
    principalAmount,
    durationMonths = 1,
    purpose = 'General Loan',
    performedBy = 'MEMBER',
  }) {
    const principal = Number(principalAmount);
    const disbursementFee = calculateBuyGoodsToMobileFee(principal);

    if (!memberId) {
      throw new Error('Member ID is required to apply for a loan');
    }

    logger.info(`[FINANCIAL CORE] Member applying for loan: ${memberName} (${memberId}), Principal: Ksh ${principal}, Buy Goods Fee: Ksh ${disbursementFee}`);

    if (!initialized || !db) {
      const interestAmount = this.roundCurrency(principal * 0.10);
      return {
        success: true,
        loanId: `LN_${Date.now()}`,
        status: 'PENDING',
        principalAmount: principal,
        disbursementFee,
        profitAmount: interestAmount,
        totalRepayment: this.roundCurrency(principal + interestAmount + disbursementFee),
        totalRequiredFromTreasury: this.roundCurrency(principal + disbursementFee),
      };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        const interestRate = 10.0;
        // Interest (10%) is strictly applied to principal only (not on disbursementFee)
        const profitAmount = this.roundCurrency(principal * (interestRate / 100));
        const totalRepayment = this.roundCurrency(principal + profitAmount + disbursementFee);
        const totalRequiredFromTreasury = this.roundCurrency(principal + disbursementFee);

        // --- ALL READS FIRST (including concurrent-safe active/pending loan re-check) ---
        const activeStatuses = ['PENDING', 'APPROVED', 'DISBURSED', 'Pending', 'Approved', 'Disbursed'];
        const activeByMemberQuery = db.collection('loans')
          .where('memberId', '==', memberId)
          .where('status', 'in', activeStatuses);
        const activeByApplicantQuery = db.collection('loans')
          .where('applicantId', '==', memberId)
          .where('status', 'in', activeStatuses);
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');

        const [activeByMemberSnap, activeByApplicantSnap, summaryDoc, configDoc] = await Promise.all([
          transaction.get(activeByMemberQuery),
          transaction.get(activeByApplicantQuery),
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);

        if (!activeByMemberSnap.empty || !activeByApplicantSnap.empty) {
          throw new Error('Member already has an active loan application or outstanding loan balance.');
        }

        let currentSummary = summaryDoc.exists ? summaryDoc.data() : this.getDefaultSummary();
        const currentConfig = configDoc.exists ? configDoc.data() : {};

        currentSummary.pendingLoans = (currentSummary.pendingLoans || 0) + 1;
        currentSummary.lastUpdated = Timestamp.now();

        // --- ALL WRITES AFTER READS ---
        transaction.set(summaryRef, currentSummary, { merge: true });
        transaction.set(configRef, {
          numPendingLoans: Number(currentConfig.numPendingLoans || 0) + 1,
          lastUpdated: Date.now(),
        }, { merge: true });

        // Create Loan document
        const loanRef = db.collection('loans').doc();
        transaction.set(loanRef, {
          loanId: loanRef.id,
          memberId,
          memberName,
          principalAmount: principal,
          disbursementFee,
          totalRequiredFromTreasury,
          interestRate,
          interestAmount: profitAmount,
          profitAmount,
          totalRepayment,
          remainingPrincipal: principal,
          remainingProfit: profitAmount,
          remainingInterest: profitAmount,
          remainingFee: disbursementFee,
          balanceRemaining: totalRepayment,
          durationMonths: Number(durationMonths),
          purpose,
          status: 'PENDING',
          appliedAt: Timestamp.now(),
          appliedBy: performedBy,
          createdAt: Timestamp.now(),
        });

        // Audit Log
        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'LOAN_APPLICATION_SUBMITTED',
          performedBy,
          targetMember: memberId,
          targetDocument: `loans/${loanRef.id}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: {
            loanId: loanRef.id,
            principalAmount: principal,
            disbursementFee,
            profitAmount,
            totalRepayment,
            totalRequiredFromTreasury,
          },
        });

        return {
          success: true,
          loanId: loanRef.id,
          status: 'PENDING',
          principalAmount: principal,
          disbursementFee,
          profitAmount,
          totalRepayment,
          totalRequiredFromTreasury,
        };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] applyLoan failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 4. Approve Loan = Immediate Manual Disbursement (Treasurer / Admin)
   */
  async approveLoan({ loanId, performedBy = 'ADMIN' }) {
    if (!loanId) {
      const err = new Error('Loan ID is required for approval');
      err.statusCode = 400;
      throw err;
    }
    logger.info(`[FINANCIAL CORE] Approving & Disbursing Loan: ${loanId} by ${performedBy}`);

    if (!initialized || !db) {
      return { success: true, loanId, status: 'APPROVED', isDisbursed: true };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        // --- ALL READS FIRST (Firestore requires all reads before any writes) ---
        const loanRef = db.collection('loans').doc(loanId);
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');

        const [loanDoc, summaryDoc, configDoc] = await Promise.all([
          transaction.get(loanRef),
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);

        if (!loanDoc.exists) {
          const err = new Error(`Loan with ID ${loanId} does not exist`);
          err.statusCode = 404;
          throw err;
        }

        const loan = loanDoc.data();
        const statusUpper = String(loan.status || 'PENDING').trim().toUpperCase();
        if (statusUpper !== 'PENDING') {
          const err = new Error(`Loan #${loanId} has already been processed (status: ${loan.status})`);
          err.statusCode = 409;
          throw err;
        }

        const principal = this.roundCurrency(
          Number(loan.principalAmount || loan.amount || loan.loanAmount || 0)
        );
        const disbursementFee = calculateBuyGoodsToMobileFee(principal);
        const rawRate = Number(loan.interestRate);
        const rateDecimal = Number.isFinite(rawRate) && rawRate > 0
          ? (rawRate > 1 ? rawRate / 100 : rawRate)
          : 0.10;
        const storedProfit = Number(loan.profitAmount ?? loan.interestAmount ?? 0);
        // Interest (10%) is strictly applied to principal only (zero interest on disbursementFee)
        const profitAmount = storedProfit > 0
          ? this.roundCurrency(storedProfit)
          : this.roundCurrency(principal * rateDecimal);
        const totalRepayment = this.roundCurrency(principal + profitAmount + disbursementFee);
        const totalDeductedFromTreasury = this.roundCurrency(principal + disbursementFee);

        const targetMemberId = loan.memberId || loan.applicantId || loan.userId || loan.applicantUid || '';
        const targetMemberName = loan.memberName || loan.applicantName || loan.applicantFullName || 'Member';

        const memberProfileRef = targetMemberId ? db.collection('member_profiles').doc(targetMemberId) : null;
        const memberProfileDoc = memberProfileRef ? await transaction.get(memberProfileRef) : null;

        // Check Treasury Cash (config/global.totalBalance is single authoritative live balance)
        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);

        if (before < totalDeductedFromTreasury) {
          const err = new Error(
            `Insufficient treasury cash to disburse loan (includes Buy Goods fee). Available: Ksh ${before}, Required: Ksh ${totalDeductedFromTreasury} (Principal: Ksh ${principal} + Fee: Ksh ${disbursementFee})`
          );
          err.statusCode = 400;
          throw err;
        }

        const after = this.roundCurrency(before - totalDeductedFromTreasury);
        const nowMs = Date.now();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();

        // Update Summary
        const nextOutstanding = this.roundCurrency(Number(currentSummary.outstandingLoans || 0) + totalRepayment);
        currentSummary.availableTreasuryCash = after;
        currentSummary.outstandingLoans = nextOutstanding;
        currentSummary.totalLoansDisbursed = this.roundCurrency(Number(currentSummary.totalLoansDisbursed || 0) + principal);
        currentSummary.totalAssets = this.roundCurrency(after + nextOutstanding);
        currentSummary.pendingLoans = Math.max(0, Number(currentSummary.pendingLoans || 1) - 1);
        currentSummary.approvedLoans = Number(currentSummary.approvedLoans || 0) + 1;
        currentSummary.lastUpdated = Timestamp.now();

        const nextConfigActiveLoans = this.roundCurrency(Number(currentConfig.activeLoans || 0) + totalRepayment);

        // --- ALL WRITES AFTER READS ---
        transaction.set(summaryRef, currentSummary, { merge: true });

        transaction.set(configRef, {
          totalBalance: after,
          activeLoans: nextConfigActiveLoans,
          totalExpectedBalance: this.roundCurrency(after + nextConfigActiveLoans),
          numActiveLoans: Number(currentConfig.numActiveLoans || 0) + 1,
          numPendingLoans: Math.max(0, Number(currentConfig.numPendingLoans || 1) - 1),
          lastUpdated: nowMs,
        }, { merge: true });

        if (memberProfileRef) {
          const profile = (memberProfileDoc && memberProfileDoc.exists)
            ? memberProfileDoc.data()
            : this.getDefaultMemberProfile(targetMemberId, targetMemberName);

          profile.totalLoans = this.roundCurrency(Number(profile.totalLoans || 0) + principal);
          profile.outstandingBalance = this.roundCurrency(Number(profile.outstandingBalance || 0) + totalRepayment);
          profile.activeLoanId = loanId;
          profile.lastActivity = Timestamp.now();
          profile.updatedAt = Timestamp.now();

          transaction.set(memberProfileRef, profile, { merge: true });
        }

        // Update Loan Document (immediate manual disbursement)
        const approvedNow = Timestamp.now();
        transaction.update(loanRef, {
          status: 'APPROVED',
          isDisbursed: true,
          disbursementMethod: 'MANUAL_TREASURER',
          principalAmount: principal,
          disbursementFee,
          totalDeductedFromTreasury,
          interestAmount: profitAmount,
          profitAmount,
          totalRepayment,
          remainingPrincipal: principal,
          remainingProfit: profitAmount,
          remainingInterest: profitAmount,
          remainingFee: disbursementFee,
          balanceRemaining: totalRepayment,
          approvedAt: approvedNow,
          approvedBy: performedBy,
          disbursedAt: approvedNow,
          disbursedBy: performedBy,
          approvedExactDate: exactDate,
          approvedExactTime: exactTime,
          updatedAt: approvedNow,
        });

        // Ledger Entry (records total treasury outflow: principal + disbursementFee)
        const ledgerRef = db.collection('ledger').doc();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: 'LOAN_DISBURSAL',
          relatedDocumentId: loanId,
          memberId: targetMemberId,
          memberName: targetMemberName,
          performedBy,
          amount: totalDeductedFromTreasury,
          principalAmount: principal,
          disbursementFee,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
          receiptNumber: `DISB_${loanId}`,
          paymentMethod: 'MANUAL_TREASURER',
          source: 'Treasurer',
          referenceId: loanId,
          notes: `Loan approved and disbursed for ${targetMemberName} (Principal KES ${this._formatKes(principal)} + Buy Goods Fee KES ${this._formatKes(disbursementFee)})`,
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        // Activity & Notification Logs
        const activityRef = db.collection('activities').doc();
        transaction.set(activityRef, {
          id: activityRef.id,
          userId: targetMemberId || performedBy,
          userName: performedBy,
          activityType: 'Loan Approval',
          amount: totalDeductedFromTreasury,
          details: `Treasurer ${performedBy} approved & disbursed loan of KES ${this._formatKes(principal)} (Buy Goods Fee KES ${this._formatKes(disbursementFee)}, Total Deducted KES ${this._formatKes(totalDeductedFromTreasury)}) for ${targetMemberName}`,
          timestamp: nowMs,
          dateStr: exactDate,
          isTreasuryAction: true,
        });

        const notifRef = db.collection('notifications').doc();
        transaction.set(notifRef, {
          id: notifRef.id,
          title: 'Loan Approved & Disbursed',
          message: `Treasurer ${performedBy} approved a loan of KES ${this._formatKes(principal)} (Fee KES ${this._formatKes(disbursementFee)}) for ${targetMemberName}.`,
          timestamp: nowMs,
          senderName: performedBy,
          type: 'loan_decision',
        });

        // Audit Log
        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'LOAN_APPROVED_AND_DISBURSED',
          performedBy,
          targetMember: targetMemberId,
          targetDocument: `loans/${loanId}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: {
            loanId,
            principalAmount: principal,
            disbursementFee,
            profitAmount,
            totalDeductedFromTreasury,
            totalRepayment,
            treasuryBalanceAfter: after,
          },
        });

        return {
          success: true,
          loanId,
          status: 'APPROVED',
          isDisbursed: true,
          principalAmount: principal,
          disbursementFee,
          profitAmount,
          totalDeductedFromTreasury,
          totalRepayment,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
        };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] approveLoan failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 5. Deny Loan (Treasurer / Admin)
   */
  async denyLoan({ loanId, reason = 'Requirements not met', performedBy = 'ADMIN' }) {
    if (!loanId) throw new Error('Loan ID is required for denial');
    logger.info(`[FINANCIAL CORE] Denying Loan: ${loanId} by ${performedBy}`);

    if (!initialized || !db) {
      return { success: true, loanId, status: 'DENIED' };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        const loanRef = db.collection('loans').doc(loanId);
        const loanDoc = await transaction.get(loanRef);

        if (!loanDoc.exists) {
          throw new Error(`Loan with ID ${loanId} does not exist`);
        }

        const loan = loanDoc.data();
        if (loan.status !== 'PENDING') {
          throw new Error(`Cannot deny loan #${loanId} because its status is '${loan.status}'`);
        }

        // Read summary & config first before any writes
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');
        const [summaryDoc, configDoc] = await Promise.all([
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);
        let currentSummary = summaryDoc.exists ? summaryDoc.data() : this.getDefaultSummary();
        const currentConfig = configDoc.exists ? configDoc.data() : {};

        currentSummary.pendingLoans = Math.max(0, (currentSummary.pendingLoans || 1) - 1);
        currentSummary.deniedLoans = (currentSummary.deniedLoans || 0) + 1;
        currentSummary.lastUpdated = Timestamp.now();

        transaction.set(summaryRef, currentSummary, { merge: true });
        transaction.set(configRef, {
          numPendingLoans: Math.max(0, Number(currentConfig.numPendingLoans || 1) - 1),
          lastUpdated: Date.now(),
        }, { merge: true });

        // Update Loan Document
        transaction.update(loanRef, {
          status: 'DENIED',
          denialReason: reason,
          deniedReason: reason,
          deniedAt: Timestamp.now(),
          deniedBy: performedBy,
          updatedAt: Timestamp.now(),
        });

        const principal = Number(loan.amount || loan.principalAmount || loan.loanAmount || 0);
        const targetMemberName = loan.applicantName || loan.applicantFullName || loan.memberName || 'Member';
        const targetMemberId = loan.applicantId || loan.userId || loan.memberId || '';
        const exactDate = new Date().toLocaleDateString('en-KE', { year: 'numeric', month: 'short', day: 'numeric' });
        const nowMs = Date.now();

        // Activity Log
        const activityRef = db.collection('activities').doc();
        transaction.set(activityRef, {
          id: activityRef.id,
          userId: targetMemberId || performedBy,
          userName: performedBy,
          activityType: 'Loan Denial',
          amount: principal,
          details: `Treasurer ${performedBy} rejected loan request of KES ${this._formatKes(principal)} for ${targetMemberName}. Reason: ${reason}`,
          timestamp: nowMs,
          dateStr: exactDate,
          isTreasuryAction: true,
        });

        // User Notification for Loan Applicant
        const notifRef = db.collection('notifications').doc();
        transaction.set(notifRef, {
          id: notifRef.id,
          title: 'Loan Request Rejected',
          message: `Treasurer ${performedBy} rejected the loan request of KES ${this._formatKes(principal)} for ${targetMemberName}. Reason: ${reason}`,
          timestamp: nowMs,
          senderName: performedBy,
          type: 'loan_decision',
        });

        // Audit Log
        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'LOAN_DENIED',
          performedBy,
          targetMember: targetMemberId || loan.memberId,
          targetDocument: `loans/${loanId}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: { loanId, reason, principalAmount: principal },
        });

        return { success: true, loanId, status: 'DENIED', reason };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] denyLoan failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 6. Record Manual Loan (Treasurer / Admin)
   */
  async recordManualLoan({
    memberId,
    memberName,
    principalAmount,
    interestRate = 10.0,
    durationMonths = 1,
    purpose = 'General Loan',
    paymentMethod = 'CASH',
    referenceId = '',
    notes = 'Manual Loan Entry',
    performedBy = 'ADMIN',
  }) {
    const principal = Number(principalAmount);
    const disbursementFee = calculateBuyGoodsToMobileFee(principal);

    if (!memberId) {
      throw new Error('Member ID is required to issue a manual loan');
    }

    logger.info(`[FINANCIAL CORE] Recording Manual Loan for ${memberName} (${memberId}), Principal: Ksh ${principal}, Buy Goods Fee: Ksh ${disbursementFee}`);

    if (!initialized || !db) {
      const rateNum = Number(interestRate);
      const rateDecimal = rateNum > 1 ? rateNum / 100 : rateNum;
      const profitAmount = this.roundCurrency(principal * rateDecimal);
      return {
        success: true,
        loanId: `LN_MN_${Date.now()}`,
        principalAmount: principal,
        disbursementFee,
        profitAmount,
        totalDeductedFromTreasury: this.roundCurrency(principal + disbursementFee),
        totalRepayment: this.roundCurrency(principal + profitAmount + disbursementFee),
      };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        // --- ALL READS FIRST (including concurrent-safe active loan re-check) ---
        const activeStatuses = ['APPROVED', 'DISBURSED', 'Approved', 'Disbursed'];
        const activeByMemberQuery = db.collection('loans')
          .where('memberId', '==', memberId)
          .where('status', 'in', activeStatuses);
        const activeByApplicantQuery = db.collection('loans')
          .where('applicantId', '==', memberId)
          .where('status', 'in', activeStatuses);
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');
        const memberProfileRef = db.collection('member_profiles').doc(memberId);

        const [
          activeByMemberSnap,
          activeByApplicantSnap,
          summaryDoc,
          configDoc,
          memberProfileDoc,
        ] = await Promise.all([
          transaction.get(activeByMemberQuery),
          transaction.get(activeByApplicantQuery),
          transaction.get(summaryRef),
          transaction.get(configRef),
          transaction.get(memberProfileRef),
        ]);

        if (!activeByMemberSnap.empty || !activeByApplicantSnap.empty) {
          throw new Error('Member already has an active outstanding loan');
        }

        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);

        const totalDeductedFromTreasury = this.roundCurrency(principal + disbursementFee);
        if (before < totalDeductedFromTreasury) {
          const err = new Error(
            `Insufficient treasury cash to issue manual loan (includes Buy Goods fee). Available: Ksh ${before}, Required: Ksh ${totalDeductedFromTreasury} (Principal: Ksh ${principal} + Fee: Ksh ${disbursementFee})`
          );
          err.statusCode = 400;
          throw err;
        }

        const after = this.roundCurrency(before - totalDeductedFromTreasury);
        const rateNum = Number(interestRate);
        const rateDecimal = rateNum > 1 ? rateNum / 100 : rateNum;
        // Interest is strictly computed on principal only (never on disbursementFee)
        const profitAmount = this.roundCurrency(principal * rateDecimal);
        const totalRepayment = this.roundCurrency(principal + profitAmount + disbursementFee);
        const nowMs = Date.now();

        const nextOutstanding = this.roundCurrency((currentSummary.outstandingLoans || 0) + totalRepayment);
        currentSummary.availableTreasuryCash = after;
        currentSummary.outstandingLoans = nextOutstanding;
        currentSummary.totalLoansDisbursed = this.roundCurrency((currentSummary.totalLoansDisbursed || 0) + principal);
        currentSummary.totalAssets = this.roundCurrency(after + nextOutstanding);
        currentSummary.approvedLoans = (currentSummary.approvedLoans || 0) + 1;
        currentSummary.lastUpdated = Timestamp.now();

        const nextConfigActiveLoans = this.roundCurrency(Number(currentConfig.activeLoans || 0) + totalRepayment);

        let profile = memberProfileDoc.exists
          ? memberProfileDoc.data()
          : this.getDefaultMemberProfile(memberId, memberName);

        profile.totalLoans = this.roundCurrency((profile.totalLoans || 0) + principal);
        profile.outstandingBalance = this.roundCurrency((profile.outstandingBalance || 0) + totalRepayment);

        const loanRef = db.collection('loans').doc();
        profile.activeLoanId = loanRef.id;
        profile.lastActivity = Timestamp.now();
        profile.updatedAt = Timestamp.now();

        // --- ALL WRITES AFTER READS ---
        transaction.set(summaryRef, currentSummary, { merge: true });

        transaction.set(configRef, {
          totalBalance: after,
          activeLoans: nextConfigActiveLoans,
          totalExpectedBalance: this.roundCurrency(after + nextConfigActiveLoans),
          numActiveLoans: Number(currentConfig.numActiveLoans || 0) + 1,
          lastUpdated: nowMs,
        }, { merge: true });

        // Record Manual Loan Document
        transaction.set(loanRef, {
          loanId: loanRef.id,
          memberId,
          memberName,
          principalAmount: principal,
          disbursementFee,
          totalDeductedFromTreasury,
          interestRate: rateNum,
          interestAmount: profitAmount,
          profitAmount,
          totalRepayment,
          remainingPrincipal: principal,
          remainingProfit: profitAmount,
          remainingInterest: profitAmount,
          remainingFee: disbursementFee,
          balanceRemaining: totalRepayment,
          durationMonths: Number(durationMonths),
          purpose,
          status: 'APPROVED',
          isDisbursed: true,
          isManual: true,
          paymentMethod,
          referenceId: referenceId || loanRef.id,
          notes,
          performedBy,
          createdAt: Timestamp.now(),
        });

        transaction.set(memberProfileRef, profile, { merge: true });

        // Ledger Entry (records total treasury outflow: principal + disbursementFee)
        const ledgerRef = db.collection('ledger').doc();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: 'MANUAL_LOAN_DISBURSAL',
          relatedDocumentId: loanRef.id,
          memberId,
          memberName,
          performedBy,
          amount: totalDeductedFromTreasury,
          principalAmount: principal,
          disbursementFee,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
          receiptNumber: referenceId || loanRef.id,
          paymentMethod,
          referenceId: loanRef.id,
          notes: `${notes} (Principal KES ${this._formatKes(principal)} + Buy Goods Fee KES ${this._formatKes(disbursementFee)})`,
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        // Audit Log
        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'MANUAL_LOAN_DISBURSED',
          performedBy,
          targetMember: memberId,
          targetDocument: `loans/${loanRef.id}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: {
            loanId: loanRef.id,
            principal,
            disbursementFee,
            profitAmount,
            totalDeductedFromTreasury,
            totalRepayment,
          },
        });

        return {
          success: true,
          loanId: loanRef.id,
          principalAmount: principal,
          disbursementFee,
          totalDeductedFromTreasury,
          totalRepayment,
          profitAmount,
          treasuryBalanceAfter: after,
        };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] recordManualLoan failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 7. Record Loan Repayment (Member / Treasurer)
   */
  async recordLoanRepayment({
    loanId,
    memberId,
    memberName,
    amount,
    paymentMethod = 'MPESA',
    receiptNumber = '',
    referenceId = '',
    notes = 'Loan Repayment',
    performedBy = 'MEMBER',
  }) {
    const repaymentAmount = Number(amount);
    if (!repaymentAmount || repaymentAmount <= 0) {
      throw new Error('Repayment amount must be a positive number');
    }

    if (!loanId) {
      throw new Error('Target Loan ID is required for recording repayment');
    }

    if (loanId === 'POOLED') {
      return this.recordPooledLoanRepayment({
        primaryLoanId: null,
        memberId,
        memberName,
        amount: repaymentAmount,
        paymentMethod,
        receiptNumber,
        referenceId,
        notes,
        performedBy,
      });
    }

    const cleanReceipt = (receiptNumber || referenceId || '').trim();
    const cleanRefId = (referenceId || '').trim();

    logger.info(`[FINANCIAL CORE] Recording Loan Repayment for Loan #${loanId}, Amount: Ksh ${repaymentAmount}`);

    if (!initialized || !db) {
      return { success: true, repaymentId: `RP_${Date.now()}`, amount: repaymentAmount };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        // --- ALL READS FIRST (Firestore requires all reads before any writes) ---
        const { receiptLockRef, refLockRef } = this._getReceiptLockRefs(cleanReceipt, cleanRefId);

        const loanRef = db.collection('loans').doc(loanId);
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');

        const [receiptLockDoc, refLockDoc, loanDoc, summaryDoc, configDoc] = await Promise.all([
          receiptLockRef ? transaction.get(receiptLockRef) : Promise.resolve(null),
          refLockRef ? transaction.get(refLockRef) : Promise.resolve(null),
          transaction.get(loanRef),
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);

        if (receiptLockDoc && receiptLockDoc.exists) {
          throw new Error(`Duplicate repayment transaction or receipt number detected: ${cleanReceipt}`);
        }
        if (refLockDoc && refLockDoc.exists) {
          throw new Error(`Duplicate repayment reference detected: ${cleanRefId}`);
        }

        if (!loanDoc.exists) {
          throw new Error(`Loan #${loanId} does not exist`);
        }

        const loan = loanDoc.data();
        const loanStatusUpper = (loan.status || '').toUpperCase();
        if (loanStatusUpper !== 'APPROVED' && loanStatusUpper !== 'DISBURSED') {
          throw new Error(`Cannot record repayment on loan #${loanId} because status is '${loan.status}'`);
        }

        const breakdown = this.resolveLoanBreakdown(loan);
        const { currentBalance } = breakdown;

        // Allow up to 1.00 KES tolerance for M-Pesa integer STK rounding on fractional full clearance
        if (repaymentAmount > currentBalance + 1.0) {
          throw new Error(`Repayment amount (Ksh ${repaymentAmount}) exceeds remaining loan balance of Ksh ${currentBalance}`);
        }

        const targetMemberId = memberId || loan.memberId || loan.userId || loan.applicantId || loan.applicantUid;
        const targetMemberName = memberName || loan.memberName || loan.applicantName || loan.applicantFullName || 'Member';

        const memberProfileRef = db.collection('member_profiles').doc(targetMemberId);
        const memberProfileDoc = await transaction.get(memberProfileRef);

        // --- COMPUTE UPDATES (Authoritative balance from config/global.totalBalance) ---
        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);
        const after = this.roundCurrency(before + repaymentAmount);

        const repaymentRef = db.collection('repayments').doc();
        const finalReceipt = cleanReceipt || repaymentRef.id;
        const nowMs = Date.now();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();

        const appliedToLoan = this.roundCurrency(Math.min(currentBalance, repaymentAmount));
        const {
          feePaid,
          profitPaid,
          principalPaid,
          newRemainingFee,
          newRemainingProfit,
          newRemainingPrincipal,
          newBalance,
          isLoanCleared,
          loanUpdates,
        } = this._computeRepaymentAllocation({
          loan,
          breakdown,
          loanId,
          repaymentId: repaymentRef.id,
          appliedToLoan,
          entryAmount: repaymentAmount,
          paymentMethod,
          receiptNumber: finalReceipt,
          recordedBy: targetMemberName,
          nowMs,
          exactDate,
          exactTime,
        });

        const currentOutstanding = Number(currentSummary.outstandingLoans || 0);
        const newOutstanding = this.roundCurrency(Math.max(0, currentOutstanding - appliedToLoan));

        currentSummary.availableTreasuryCash = after;
        currentSummary.outstandingLoans = newOutstanding;
        currentSummary.totalLoanRepayments = this.roundCurrency((currentSummary.totalLoanRepayments || 0) + appliedToLoan);
        currentSummary.totalInterestEarned = this.roundCurrency((currentSummary.totalInterestEarned || 0) + profitPaid);
        currentSummary.totalAssets = this.roundCurrency(after + newOutstanding);

        if (isLoanCleared) {
          currentSummary.clearedLoans = (currentSummary.clearedLoans || 0) + 1;
          currentSummary.approvedLoans = Math.max(0, (currentSummary.approvedLoans || 1) - 1);
        }
        currentSummary.lastUpdated = Timestamp.now();

        const configActiveLoans = this.roundCurrency(
          Math.max(0, Number(currentConfig.activeLoans || 0) - appliedToLoan)
        );
        const nextNumActiveLoans = isLoanCleared
          ? Math.max(0, Number(currentConfig.numActiveLoans || 1) - 1)
          : Number(currentConfig.numActiveLoans || 0);

        let profile = memberProfileDoc.exists
          ? memberProfileDoc.data()
          : this.getDefaultMemberProfile(targetMemberId, targetMemberName);

        profile.totalRepaid = this.roundCurrency((profile.totalRepaid || 0) + appliedToLoan);
        profile.interestPaid = this.roundCurrency((profile.interestPaid || 0) + profitPaid);
        profile.outstandingBalance = this.roundCurrency(Math.max(0, (profile.outstandingBalance || 0) - appliedToLoan));
        if (isLoanCleared) {
          profile.activeLoanId = null;
        }
        profile.lastActivity = Timestamp.now();
        profile.updatedAt = Timestamp.now();

        // --- ALL WRITES AFTER READS ---
        this._writeReceiptLocks(transaction, {
          receiptLockRef,
          refLockRef,
          cleanReceipt,
          cleanRefId,
          extraFields: { loanId },
          amount: repaymentAmount,
        });

        transaction.set(summaryRef, currentSummary, { merge: true });

        transaction.set(configRef, {
          totalBalance: after,
          activeLoans: configActiveLoans,
          totalExpectedBalance: this.roundCurrency(after + configActiveLoans),
          numActiveLoans: nextNumActiveLoans,
          lastUpdated: nowMs,
        }, { merge: true });

        transaction.update(loanRef, loanUpdates);
        transaction.set(memberProfileRef, profile, { merge: true });

        transaction.set(repaymentRef, {
          repaymentId: repaymentRef.id,
          loanId,
          memberId: targetMemberId,
          memberName: targetMemberName,
          amount: appliedToLoan,
          paidTotalAmount: repaymentAmount,
          principalPortion: principalPaid,
          profitPortion: profitPaid,
          feePortion: feePaid,
          paymentMethod,
          receiptNumber: finalReceipt,
          referenceId: referenceId || finalReceipt,
          notes,
          performedBy,
          createdAt: Timestamp.now(),
        });

        const ledgerRef = db.collection('ledger').doc();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: isLoanCleared ? 'Loan Clearance' : 'Loan Repayment',
          relatedDocumentId: loanId,
          memberId: targetMemberId,
          memberName: targetMemberName,
          performedBy,
          amount: repaymentAmount,
          appliedToLoan,
          principalPortion: principalPaid,
          profitPortion: profitPaid,
          feePortion: feePaid,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
          receiptNumber: finalReceipt,
          paymentMethod,
          referenceId: loanId,
          source: 'Member',
          notes,
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        const activityRef = db.collection('activities').doc();
        transaction.set(activityRef, {
          id: activityRef.id,
          userId: targetMemberId,
          userName: targetMemberName,
          activityType: isLoanCleared ? 'Loan Repayment Completion' : 'Loan Repayment',
          amount: repaymentAmount,
          details: isLoanCleared
            ? `Completed loan repayment of KES ${this._formatKes(repaymentAmount)}. Loan cleared! (Receipt: ${finalReceipt})`
            : `Paid loan instalment of KES ${this._formatKes(repaymentAmount)} (Receipt: ${finalReceipt})`,
          timestamp: nowMs,
          dateStr: exactDate,
          isTreasuryAction: false,
        });

        const notifRef = db.collection('notifications').doc();
        transaction.set(notifRef, {
          id: notifRef.id,
          title: 'Loan Repayment',
          message: `${targetMemberName} repaid KES ${this._formatKes(repaymentAmount)} towards their loan.`,
          timestamp: nowMs,
          senderName: targetMemberName,
          type: 'loan_repayment',
        });

        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'LOAN_REPAYMENT_RECORDED',
          performedBy,
          targetMember: targetMemberId,
          targetDocument: `repayments/${repaymentRef.id}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: {
            loanId,
            repaymentAmount,
            feePaid,
            principalPaid,
            profitPaid,
            remainingFee: newRemainingFee,
            remainingPrincipal: newRemainingPrincipal,
            remainingProfit: newRemainingProfit,
            balanceRemaining: newBalance,
            isLoanCleared,
            treasuryBalanceAfter: after,
          },
        });

        return {
          success: true,
          repaymentId: repaymentRef.id,
          receiptNumber: finalReceipt,
          amount: repaymentAmount,
          appliedToLoan,
          feePaid,
          principalPaid,
          profitPaid,
          remainingFee: newRemainingFee,
          remainingPrincipal: newRemainingPrincipal,
          remainingProfit: newRemainingProfit,
          balanceRemaining: newBalance,
          isLoanCleared,
          treasuryBalanceAfter: after,
        };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] recordLoanRepayment failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 7b. Record Pooled Loan Repayment with FIFO Waterfall Settlement Across Active Loans
   * - Sorts all active unpaid loans for the member in ascending FIFO order (oldest first).
   * - Settles oldest loan first (reducing profit then principal, marking CLEARED if settled),
   *   and automatically carries any overflow into subsequent active loans sequentially.
   * - Updates all affected loans, repayments, ledger, summary/statistics, config/global.totalBalance,
   *   member_profiles, activities, notifications, and audit_logs atomically.
   */
  async recordPooledLoanRepayment({
    primaryLoanId = null,
    memberId,
    memberName,
    amount,
    paymentMethod = 'MPESA',
    receiptNumber = '',
    referenceId = '',
    notes = 'Loan Repayment',
    performedBy = 'MEMBER',
  }) {
    const repaymentAmount = Number(amount);
    if (!Number.isFinite(repaymentAmount) || repaymentAmount <= 0) {
      throw new Error('Repayment amount must be a positive number');
    }

    const cleanPrimaryLoanId = primaryLoanId && primaryLoanId !== 'POOLED' ? String(primaryLoanId).trim() : null;
    const cleanReceipt = (receiptNumber || referenceId || '').trim();
    const cleanRefId = (referenceId || '').trim();

    logger.info(
      `[FINANCIAL CORE] Recording Pooled FIFO Loan Repayment (Member: ${memberId || 'UNKNOWN'}, PrimaryLoan: ${cleanPrimaryLoanId || 'NONE'}), Amount: Ksh ${repaymentAmount}`
    );

    if (!initialized || !db) {
      return {
        success: true,
        repaymentId: `RP_${Date.now()}`,
        amount: repaymentAmount,
        allocations: [],
      };
    }

    try {
      // Pre-query candidate loan references outside transaction (Firestore tx requires all reads by Ref before writes)
      let effectiveMemberId = (memberId && memberId !== 'UNKNOWN_MEMBER' && memberId !== 'ANONYMOUS')
        ? String(memberId).trim()
        : '';

      if (!effectiveMemberId && cleanPrimaryLoanId) {
        const primarySnap = await db.collection('loans').doc(cleanPrimaryLoanId).get();
        if (primarySnap.exists) {
          const pData = primarySnap.data();
          effectiveMemberId = pData.memberId || pData.userId || pData.applicantId || pData.applicantUid || '';
        }
      }

      const candidateLoanIdSet = new Set();
      if (cleanPrimaryLoanId) {
        candidateLoanIdSet.add(cleanPrimaryLoanId);
      }

      if (effectiveMemberId) {
        const [byMemberId, byUserId, byApplicantId, byApplicantUid] = await Promise.all([
          db.collection('loans').where('memberId', '==', effectiveMemberId).get(),
          db.collection('loans').where('userId', '==', effectiveMemberId).get(),
          db.collection('loans').where('applicantId', '==', effectiveMemberId).get(),
          db.collection('loans').where('applicantUid', '==', effectiveMemberId).get(),
        ]);
        for (const snap of [byMemberId, byUserId, byApplicantId, byApplicantUid]) {
          for (const doc of snap.docs) {
            candidateLoanIdSet.add(doc.id);
          }
        }
      }

      const candidateLoanIds = Array.from(candidateLoanIdSet);
      if (candidateLoanIds.length === 0) {
        throw new Error('No active unpaid loans found for repayment');
      }

      return await db.runTransaction(async (transaction) => {
        // --- ALL READS FIRST ---
        const { receiptLockRef, refLockRef } = this._getReceiptLockRefs(cleanReceipt, cleanRefId);
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');
        const memberProfileRef = effectiveMemberId ? db.collection('member_profiles').doc(effectiveMemberId) : null;

        const [
          receiptLockDoc,
          refLockDoc,
          summaryDoc,
          configDoc,
          memberProfileDoc,
          ...loanDocs
        ] = await Promise.all([
          receiptLockRef ? transaction.get(receiptLockRef) : Promise.resolve(null),
          refLockRef ? transaction.get(refLockRef) : Promise.resolve(null),
          transaction.get(summaryRef),
          transaction.get(configRef),
          memberProfileRef ? transaction.get(memberProfileRef) : Promise.resolve(null),
          ...candidateLoanIds.map((id) => transaction.get(db.collection('loans').doc(id))),
        ]);

        if (receiptLockDoc && receiptLockDoc.exists) {
          throw new Error(`Duplicate repayment transaction or receipt number detected: ${cleanReceipt}`);
        }
        if (refLockDoc && refLockDoc.exists) {
          throw new Error(`Duplicate repayment reference detected: ${cleanRefId}`);
        }

        const activeLoans = [];
        for (const loanDoc of loanDocs) {
          if (!loanDoc.exists) continue;
          const loan = loanDoc.data();
          const statusUpper = (loan.status || '').toUpperCase();
          if (statusUpper !== 'APPROVED' && statusUpper !== 'DISBURSED') continue;
          const breakdown = this.resolveLoanBreakdown(loan);
          if (breakdown.currentBalance <= 0.01) continue;
          activeLoans.push({
            id: loanDoc.id,
            ref: db.collection('loans').doc(loanDoc.id),
            loan,
            breakdown,
            timestampMs: this.getLoanTimestampMs(loan),
          });
        }

        if (activeLoans.length === 0) {
          throw new Error('No active unpaid loans found for repayment');
        }

        // Sort strictly FIFO: oldest loan first, tie-break deterministically
        activeLoans.sort((a, b) => {
          if (a.timestampMs !== b.timestampMs) return a.timestampMs - b.timestampMs;
          if (cleanPrimaryLoanId) {
            if (a.id === cleanPrimaryLoanId) return -1;
            if (b.id === cleanPrimaryLoanId) return 1;
          }
          return a.id.localeCompare(b.id);
        });

        const totalPooledBalance = this.roundCurrency(
          activeLoans.reduce((sum, item) => sum + item.breakdown.currentBalance, 0)
        );

        // Allow up to 1.00 KES tolerance for M-Pesa integer STK rounding on fractional full clearance
        if (repaymentAmount > totalPooledBalance + 1.0) {
          throw new Error(
            `Repayment amount (Ksh ${repaymentAmount}) exceeds total outstanding loan balance of Ksh ${totalPooledBalance}`
          );
        }

        const firstLoan = activeLoans[0].loan;
        const targetMemberId = effectiveMemberId ||
          firstLoan.memberId ||
          firstLoan.userId ||
          firstLoan.applicantId ||
          firstLoan.applicantUid ||
          'UNKNOWN_MEMBER';
        const targetMemberName = memberName ||
          firstLoan.memberName ||
          firstLoan.applicantName ||
          firstLoan.applicantFullName ||
          'Member';

        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);
        const after = this.roundCurrency(before + repaymentAmount);

        const nowMs = Date.now();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();
        const primaryBatchReceipt = cleanReceipt || db.collection('repayments').doc().id;

        // --- FIFO WATERFALL ALLOCATION ---
        let remainingCash = repaymentAmount;
        let totalAppliedToLoans = 0;
        let totalFeePaid = 0;
        let totalProfitPaid = 0;
        let totalPrincipalPaid = 0;
        let clearedCount = 0;
        const allocations = [];
        const clearedLoanIds = new Set();

        for (const item of activeLoans) {
          if (remainingCash <= 0.0001) break;
          const appliedToLoan = this.roundCurrency(Math.min(item.breakdown.currentBalance, remainingCash));
          if (appliedToLoan <= 0) continue;

          const repaymentDocRef = db.collection('repayments').doc();
          const {
            feePaid,
            profitPaid,
            principalPaid,
            newRemainingFee,
            newRemainingProfit,
            newRemainingPrincipal,
            newBalance,
            isLoanCleared,
            loanUpdates,
          } = this._computeRepaymentAllocation({
            loan: item.loan,
            breakdown: item.breakdown,
            loanId: item.id,
            repaymentId: repaymentDocRef.id,
            appliedToLoan,
            entryAmount: appliedToLoan,
            paymentMethod,
            receiptNumber: primaryBatchReceipt,
            recordedBy: targetMemberName,
            nowMs,
            exactDate,
            exactTime,
          });

          if (isLoanCleared) {
            clearedCount += 1;
            clearedLoanIds.add(item.id);
          }

          remainingCash = this.roundCurrency(Math.max(0, remainingCash - appliedToLoan));
          totalAppliedToLoans = this.roundCurrency(totalAppliedToLoans + appliedToLoan);
          totalFeePaid = this.roundCurrency(totalFeePaid + feePaid);
          totalProfitPaid = this.roundCurrency(totalProfitPaid + profitPaid);
          totalPrincipalPaid = this.roundCurrency(totalPrincipalPaid + principalPaid);

          allocations.push({
            loanId: item.id,
            loanRef: item.ref,
            loanUpdates,
            repaymentDocRef,
            appliedToLoan,
            feePaid,
            principalPaid,
            profitPaid,
            remainingFee: newRemainingFee,
            remainingPrincipal: newRemainingPrincipal,
            remainingProfit: newRemainingProfit,
            balanceRemaining: newBalance,
            isLoanCleared,
          });
        }

        const currentOutstanding = Number(currentSummary.outstandingLoans || 0);
        const newOutstanding = this.roundCurrency(Math.max(0, currentOutstanding - totalAppliedToLoans));

        currentSummary.availableTreasuryCash = after;
        currentSummary.outstandingLoans = newOutstanding;
        currentSummary.totalLoanRepayments = this.roundCurrency((currentSummary.totalLoanRepayments || 0) + totalAppliedToLoans);
        currentSummary.totalInterestEarned = this.roundCurrency((currentSummary.totalInterestEarned || 0) + totalProfitPaid);
        currentSummary.totalAssets = this.roundCurrency(after + newOutstanding);

        if (clearedCount > 0) {
          currentSummary.clearedLoans = (currentSummary.clearedLoans || 0) + clearedCount;
          currentSummary.approvedLoans = Math.max(0, (currentSummary.approvedLoans || clearedCount) - clearedCount);
        }
        currentSummary.lastUpdated = Timestamp.now();

        const configActiveLoans = this.roundCurrency(
          Math.max(0, Number(currentConfig.activeLoans || 0) - totalAppliedToLoans)
        );
        const nextNumActiveLoans = Math.max(
          0,
          Number(currentConfig.numActiveLoans ?? activeLoans.length) - clearedCount
        );

        const nextRemainingLoan = activeLoans.find((item) => !clearedLoanIds.has(item.id)) || null;

        let profile = memberProfileDoc && memberProfileDoc.exists
          ? memberProfileDoc.data()
          : this.getDefaultMemberProfile(targetMemberId, targetMemberName);

        profile.totalRepaid = this.roundCurrency((profile.totalRepaid || 0) + totalAppliedToLoans);
        profile.interestPaid = this.roundCurrency((profile.interestPaid || 0) + totalProfitPaid);
        profile.outstandingBalance = this.roundCurrency(Math.max(0, (profile.outstandingBalance || 0) - totalAppliedToLoans));
        profile.activeLoanId = nextRemainingLoan ? nextRemainingLoan.id : null;
        profile.lastActivity = Timestamp.now();
        profile.updatedAt = Timestamp.now();

        // --- ALL WRITES AFTER READS ---
        const lockLoanIds = allocations.map((a) => a.loanId);
        this._writeReceiptLocks(transaction, {
          receiptLockRef,
          refLockRef,
          cleanReceipt,
          cleanRefId,
          extraFields: {
            loanId: allocations.length > 1 ? 'POOLED' : allocations[0].loanId,
            loanIds: lockLoanIds,
          },
          amount: repaymentAmount,
        });

        transaction.set(summaryRef, currentSummary, { merge: true });

        transaction.set(configRef, {
          totalBalance: after,
          activeLoans: configActiveLoans,
          totalExpectedBalance: this.roundCurrency(after + configActiveLoans),
          numActiveLoans: nextNumActiveLoans,
          lastUpdated: nowMs,
        }, { merge: true });

        if (memberProfileRef) {
          transaction.set(memberProfileRef, profile, { merge: true });
        }

        let runningBefore = before;
        allocations.forEach((alloc, idx) => {
          const isLast = idx === allocations.length - 1;
          const cashPortion = isLast
            ? this.roundCurrency(alloc.appliedToLoan + remainingCash)
            : alloc.appliedToLoan;
          const runningAfter = this.roundCurrency(runningBefore + cashPortion);

          transaction.update(alloc.loanRef, alloc.loanUpdates);

          transaction.set(alloc.repaymentDocRef, {
            repaymentId: alloc.repaymentDocRef.id,
            loanId: alloc.loanId,
            memberId: targetMemberId,
            memberName: targetMemberName,
            amount: alloc.appliedToLoan,
            paidTotalAmount: repaymentAmount,
            feePortion: alloc.feePaid,
            principalPortion: alloc.principalPaid,
            profitPortion: alloc.profitPaid,
            paymentMethod,
            receiptNumber: primaryBatchReceipt,
            referenceId: referenceId || primaryBatchReceipt,
            notes,
            performedBy,
            createdAt: Timestamp.now(),
          });

          const ledgerRef = db.collection('ledger').doc();
          transaction.set(ledgerRef, {
            ledgerId: ledgerRef.id,
            transactionType: alloc.isLoanCleared ? 'Loan Clearance' : 'Loan Repayment',
            relatedDocumentId: alloc.loanId,
            memberId: targetMemberId,
            memberName: targetMemberName,
            performedBy,
            amount: cashPortion,
            appliedToLoan: alloc.appliedToLoan,
            feePortion: alloc.feePaid,
            principalPortion: alloc.principalPaid,
            profitPortion: alloc.profitPaid,
            treasuryBalanceBefore: runningBefore,
            treasuryBalanceAfter: runningAfter,
            receiptNumber: primaryBatchReceipt,
            paymentMethod,
            referenceId: alloc.loanId,
            source: 'Member',
            notes: allocations.length > 1
              ? `${notes} (FIFO Allocation ${idx + 1}/${allocations.length} -> Loan #${alloc.loanId})`
              : notes,
            date,
            exactDate,
            exactTime,
            serverTimestamp: Timestamp.now(),
          });

          runningBefore = runningAfter;
        });

        const allCleared = nextRemainingLoan === null;
        const formattedPaid = this._formatKes(repaymentAmount);
        const activityRef = db.collection('activities').doc();
        transaction.set(activityRef, {
          id: activityRef.id,
          userId: targetMemberId,
          userName: targetMemberName,
          activityType: allCleared ? 'Loan Repayment Completion' : 'Loan Repayment',
          amount: repaymentAmount,
          details: allocations.length > 1
            ? `Paid KES ${formattedPaid} across ${allocations.length} active loans via FIFO (${clearedCount} cleared) (Receipt: ${primaryBatchReceipt})`
            : (allocations[0].isLoanCleared
                ? `Completed loan repayment of KES ${formattedPaid}. Loan cleared! (Receipt: ${primaryBatchReceipt})`
                : `Paid loan instalment of KES ${formattedPaid} (Receipt: ${primaryBatchReceipt})`),
          timestamp: nowMs,
          dateStr: exactDate,
          isTreasuryAction: false,
        });

        const notifRef = db.collection('notifications').doc();
        transaction.set(notifRef, {
          id: notifRef.id,
          title: 'Loan Repayment',
          message: allocations.length > 1
            ? `${targetMemberName} repaid KES ${formattedPaid} across ${allocations.length} loans (${clearedCount} cleared).`
            : `${targetMemberName} repaid KES ${formattedPaid} towards their loan.`,
          timestamp: nowMs,
          senderName: targetMemberName,
          type: 'loan_repayment',
        });

        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: allocations.length > 1 ? 'POOLED_LOAN_REPAYMENT_RECORDED' : 'LOAN_REPAYMENT_RECORDED',
          performedBy,
          targetMember: targetMemberId,
          targetDocument: `repayments/${allocations[0].repaymentDocRef.id}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: {
            repaymentAmount,
            totalAppliedToLoans,
            totalFeePaid,
            totalPrincipalPaid,
            totalProfitPaid,
            clearedCount,
            treasuryBalanceAfter: after,
            allocations: allocations.map((a) => ({
              loanId: a.loanId,
              appliedToLoan: a.appliedToLoan,
              feePaid: a.feePaid,
              principalPaid: a.principalPaid,
              profitPaid: a.profitPaid,
              remainingFee: a.remainingFee,
              remainingPrincipal: a.remainingPrincipal,
              remainingProfit: a.remainingProfit,
              balanceRemaining: a.balanceRemaining,
              isLoanCleared: a.isLoanCleared,
            })),
          },
        });

        const firstAlloc = allocations[0];
        return {
          success: true,
          repaymentId: firstAlloc.repaymentDocRef.id,
          receiptNumber: primaryBatchReceipt,
          amount: repaymentAmount,
          totalAppliedToLoans,
          feePaid: totalFeePaid,
          principalPaid: totalPrincipalPaid,
          profitPaid: totalProfitPaid,
          remainingFee: firstAlloc.remainingFee,
          remainingPrincipal: firstAlloc.remainingPrincipal,
          remainingProfit: firstAlloc.remainingProfit,
          balanceRemaining: firstAlloc.balanceRemaining,
          isLoanCleared: allCleared,
          clearedCount,
          treasuryBalanceAfter: after,
          allocations: allocations.map((a) => ({
            loanId: a.loanId,
            appliedToLoan: a.appliedToLoan,
            feePaid: a.feePaid,
            principalPaid: a.principalPaid,
            profitPaid: a.profitPaid,
            remainingFee: a.remainingFee,
            remainingPrincipal: a.remainingPrincipal,
            remainingProfit: a.remainingProfit,
            balanceRemaining: a.balanceRemaining,
            isLoanCleared: a.isLoanCleared,
          })),
        };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] recordPooledLoanRepayment failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 8. Clear Loan (Treasurer / Admin)
   */
  async clearLoan({ loanId, notes = 'Loan Cleared', performedBy = 'ADMIN' }) {
    if (!loanId) throw new Error('Loan ID is required');
    logger.info(`[FINANCIAL CORE] Clearing Loan #${loanId} by ${performedBy}`);

    if (!initialized || !db) {
      return { success: true, loanId, status: 'CLEARED' };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        // --- ALL READS FIRST ---
        const loanRef = db.collection('loans').doc(loanId);
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');

        const [loanDoc, summaryDoc, configDoc] = await Promise.all([
          transaction.get(loanRef),
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);

        if (!loanDoc.exists) throw new Error(`Loan #${loanId} not found`);

        const loan = loanDoc.data();
        if (String(loan.status || '').toUpperCase() === 'CLEARED') {
          throw new Error(`Loan #${loanId} has already been cleared`);
        }

        const remaining = this.roundCurrency(Number(loan.balanceRemaining || 0));
        const targetMemberId = loan.memberId || loan.applicantId || loan.userId || loan.applicantUid || '';
        const targetMemberName = loan.memberName || loan.applicantName || loan.applicantFullName || 'Member';
        const memberProfileRef = targetMemberId ? db.collection('member_profiles').doc(targetMemberId) : null;
        const memberProfileDoc = memberProfileRef ? await transaction.get(memberProfileRef) : null;

        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);

        currentSummary.availableTreasuryCash = before;
        currentSummary.outstandingLoans = this.roundCurrency(Math.max(0, (currentSummary.outstandingLoans || 0) - remaining));
        currentSummary.clearedLoans = (currentSummary.clearedLoans || 0) + 1;
        currentSummary.approvedLoans = Math.max(0, (currentSummary.approvedLoans || 1) - 1);
        currentSummary.totalAssets = this.roundCurrency(before + currentSummary.outstandingLoans);
        currentSummary.lastUpdated = Timestamp.now();

        const configActiveLoans = this.roundCurrency(Math.max(0, Number(currentConfig.activeLoans || 0) - remaining));
        const nextNumActiveLoans = Math.max(0, Number(currentConfig.numActiveLoans || 1) - 1);
        const receiptNumber = `CLR_${loanId}`;
        const { date, exactDate, exactTime } = this.getFormattedDateTime();

        // --- ALL WRITES AFTER READS ---
        transaction.set(summaryRef, currentSummary, { merge: true });
        transaction.set(configRef, {
          totalBalance: before,
          activeLoans: configActiveLoans,
          totalExpectedBalance: this.roundCurrency(before + configActiveLoans),
          numActiveLoans: nextNumActiveLoans,
          lastUpdated: Date.now(),
        }, { merge: true });

        if (memberProfileRef && memberProfileDoc && memberProfileDoc.exists) {
          const profile = memberProfileDoc.data();
          transaction.set(memberProfileRef, {
            outstandingBalance: this.roundCurrency(Math.max(0, (profile.outstandingBalance || 0) - remaining)),
            activeLoanId: null,
            lastActivity: Timestamp.now(),
            updatedAt: Timestamp.now(),
          }, { merge: true });
        }

        transaction.update(loanRef, {
          status: 'CLEARED',
          remainingPrincipal: 0,
          remainingProfit: 0,
          remainingInterest: 0,
          remainingFee: 0,
          balanceRemaining: 0,
          clearedAt: Timestamp.now(),
          clearedBy: performedBy,
          notes,
        });

        const ledgerRef = db.collection('ledger').doc();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: 'Loan Clearance',
          relatedDocumentId: loanId,
          memberId: targetMemberId,
          memberName: targetMemberName,
          performedBy,
          amount: remaining,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: before,
          paymentMethod: 'LOAN_CLEARANCE',
          receiptNumber,
          source: 'Treasurer',
          notes,
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'LOAN_CLEARED',
          performedBy,
          targetMember: targetMemberId,
          targetDocument: `loans/${loanId}`,
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: { loanId, remainingWrittenOff: remaining },
        });

        return { success: true, loanId, status: 'CLEARED' };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] clearLoan failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 9. Manual Treasury Adjustment
   */
  async manualTreasuryAdjustment({ amount, reason = 'Adjustment', type = 'CREDIT', performedBy = 'ADMIN' }) {
    const adjAmount = this.roundCurrency(Math.abs(Number(amount)));
    if (!adjAmount) throw new Error('Adjustment amount must be greater than zero');

    logger.info(`[FINANCIAL CORE] Manual Treasury Adjustment (${type}): Ksh ${adjAmount}`);

    if (!initialized || !db) {
      return { success: true, amount: adjAmount };
    }

    try {
      return await db.runTransaction(async (transaction) => {
        const summaryRef = db.collection('summary').doc('statistics');
        const configRef = db.collection('config').doc('global');
        const [summaryDoc, configDoc] = await Promise.all([
          transaction.get(summaryRef),
          transaction.get(configRef),
        ]);

        const {
          balance: before,
          currentConfig,
          currentSummary,
        } = this.resolveAuthoritativeTreasuryBalance(configDoc, summaryDoc);

        const isCredit = type.toUpperCase() === 'CREDIT';
        if (!isCredit && before < adjAmount) {
          throw new Error(`Insufficient treasury funds for debit adjustment. Available: Ksh ${before}, Requested: Ksh ${adjAmount}`);
        }

        const after = this.roundCurrency(isCredit ? before + adjAmount : before - adjAmount);
        const nowMs = Date.now();

        currentSummary.availableTreasuryCash = after;
        currentSummary.totalAssets = this.roundCurrency(after + Number(currentSummary.outstandingLoans || 0));
        currentSummary.lastUpdated = Timestamp.now();

        transaction.set(summaryRef, currentSummary, { merge: true });
        transaction.set(configRef, {
          totalBalance: after,
          totalExpectedBalance: this.roundCurrency(after + Number(currentConfig.activeLoans || 0)),
          lastUpdated: nowMs,
        }, { merge: true });

        // Ledger Entry
        const ledgerRef = db.collection('ledger').doc();
        const { date, exactDate, exactTime } = this.getFormattedDateTime();
        transaction.set(ledgerRef, {
          ledgerId: ledgerRef.id,
          transactionType: isCredit ? 'TREASURY_CREDIT_ADJUSTMENT' : 'TREASURY_DEBIT_ADJUSTMENT',
          memberId: 'SYSTEM',
          memberName: 'Treasury Admin',
          performedBy,
          amount: adjAmount,
          treasuryBalanceBefore: before,
          treasuryBalanceAfter: after,
          receiptNumber: `ADJ_${Date.now()}`,
          paymentMethod: 'MANUAL_ADJUSTMENT',
          referenceId: ledgerRef.id,
          notes: reason,
          date,
          exactDate,
          exactTime,
          serverTimestamp: Timestamp.now(),
        });

        // Audit Log
        const auditRef = db.collection('audit_logs').doc();
        transaction.set(auditRef, {
          action: 'MANUAL_TREASURY_ADJUSTMENT',
          performedBy,
          targetMember: 'SYSTEM',
          targetDocument: 'config/global',
          timestamp: Timestamp.now(),
          result: 'SUCCESS',
          details: { amount: adjAmount, type, reason, before, after },
        });

        return { success: true, availableTreasuryCash: after, totalBalance: after };
      });
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] manualTreasuryAdjustment failed: ${error.message}`);
      throw error;
    }
  }

  /**
   * 10. Get Member Financial Statement
   */
  async getMemberFinancialStatement(memberId) {
    if (!memberId) throw new Error('Member ID is required to retrieve financial statement');

    if (!initialized || !db) {
      return {
        memberId,
        memberName: 'Dev Member',
        totalContributions: 50000.0,
        totalLoans: 20000.0,
        outstandingBalance: 5000.0,
        totalRepaid: 17000.0,
        interestPaid: 2000.0,
        activeLoan: { loanId: 'LN_DEV_123', status: 'APPROVED', balanceRemaining: 5000.0 },
        recentContributions: [],
        recentRepayments: [],
      };
    }

    try {
      // 1. Get profile document
      const profileDoc = await db.collection('member_profiles').doc(memberId).get();
      let profile = profileDoc.exists ? profileDoc.data() : this.getDefaultMemberProfile(memberId, '');

      // 2. Fetch active loan if any
      let activeLoan = null;
      if (profile.activeLoanId) {
        const loanDoc = await db.collection('loans').doc(profile.activeLoanId).get();
        if (loanDoc.exists) {
          activeLoan = { loanId: loanDoc.id, ...loanDoc.data() };
        }
      }

      // 3. Fetch recent contributions (last 10)
      const contribSnap = await db.collection('contributions')
        .where('memberId', '==', memberId)
        .limit(10)
        .get();
      const recentContributions = contribSnap.docs.map(doc => ({ id: doc.id, ...doc.data() }));

      // 4. Fetch recent repayments (last 10)
      const repaymentSnap = await db.collection('repayments')
        .where('memberId', '==', memberId)
        .limit(10)
        .get();
      const recentRepayments = repaymentSnap.docs.map(doc => ({ id: doc.id, ...doc.data() }));

      return {
        ...profile,
        activeLoan,
        recentContributions,
        recentRepayments,
      };
    } catch (error) {
      logger.error(`[FINANCIAL CORE ERROR] getMemberFinancialStatement failed: ${error.message}`);
      throw error;
    }
  }
}

module.exports = new FinancialService();
