package com.example.repository

import com.example.models.User
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : AuthRepository {

    private fun parseApiErrorMessage(rawErrorBody: String?, fallback: String): String {
        if (rawErrorBody.isNullOrBlank()) return fallback
        return try {
            val json = org.json.JSONObject(rawErrorBody)
            json.optString("error").ifBlank { json.optString("message").ifBlank { fallback } }
        } catch (_: Exception) {
            fallback
        }
    }

    override suspend fun registerUser(
        fullName: String,
        idNumber: String,
        phoneNumber: String,
        email: String,
        password: CharSequence
    ): Result<User> {
        return try {
            // 1. Create Firebase Authentication Account
            val authResult = try {
                withTimeout(10000L) {
                    firebaseAuth.createUserWithEmailAndPassword(email, password.toString()).await()
                }
            } catch (ex: Exception) {
                return Result.failure(Exception(com.example.common.UserErrorMapper.fromAuthException(ex, isLogin = false, fallback = "Sign up failed.")))
            }
            val firebaseUser = authResult.user ?: return Result.failure(Exception("Sign up failed."))

            // 2. Ensure fresh ID token before calling backend onboarding endpoint
            runCatching {
                withTimeout(10000L) {
                    firebaseUser.getIdToken(true).await()
                }
            }

            // 3. Atomically create Firestore profile & assign role on the backend
            //    (0 users in Firestore -> Admin, otherwise -> Member)
            val response = try {
                com.example.network.ApiClient.apiService.onboardUser(
                    com.example.network.OnboardUserRequest(
                        fullName = fullName,
                        idNumber = idNumber,
                        phoneNumber = phoneNumber
                    )
                )
            } catch (ex: Exception) {
                runCatching { firebaseUser.delete().await() }
                return Result.failure(Exception(com.example.common.UserErrorMapper.fromException(ex, "Sign up failed.")))
            }

            if (!response.isSuccessful) {
                val errMsg = parseApiErrorMessage(response.errorBody()?.string(), "Sign up failed.")
                runCatching { firebaseUser.delete().await() }
                return Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(errMsg, "Sign up failed.")))
            }

            val dto = response.body()?.data
            if (dto == null || dto.role.isNullOrBlank()) {
                runCatching { firebaseUser.delete().await() }
                return Result.failure(Exception("Sign up failed."))
            }

            val nowMs = System.currentTimeMillis()
            val user = User(
                uid = dto.uid ?: firebaseUser.uid,
                fullName = dto.fullName ?: fullName,
                idNumber = dto.idNumber ?: idNumber,
                phoneNumber = dto.phoneNumber ?: phoneNumber,
                email = dto.email ?: email,
                role = dto.role,
                status = dto.status ?: "Active",
                isDeleted = dto.isDeleted ?: false,
                createdAt = dto.createdAt ?: nowMs,
                lastLogin = dto.lastLogin ?: nowMs
            )

            Result.success(user)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun loginUser(
        email: String,
        password: CharSequence
    ): Result<User> {
        return try {
            // 1. Authenticate with Firebase Auth
            val authResult = try {
                withTimeout(10000L) {
                    firebaseAuth.signInWithEmailAndPassword(email, password.toString()).await()
                }
            } catch (ex: Exception) {
                return Result.failure(Exception(com.example.common.UserErrorMapper.fromAuthException(ex, isLogin = true)))
            }
            val firebaseUser = authResult.user ?: return Result.failure(Exception(com.example.common.UserErrorMapper.LOGIN_INVALID_CREDENTIALS))

            // 2. Fetch user profile from Firestore
            val userDoc = try {
                withTimeout(8000L) {
                    firestore.collection("users")
                        .document(firebaseUser.uid)
                        .get()
                        .await()
                }
            } catch (ex: Exception) {
                return Result.failure(Exception(com.example.common.UserErrorMapper.fromException(ex, "Sign in failed.")))
            }

            // 3. First sign-in without a Firestore profile: onboard atomically via backend
            if (!userDoc.exists()) {
                runCatching {
                    withTimeout(10000L) {
                        firebaseUser.getIdToken(true).await()
                    }
                }
                val onboardResponse = try {
                    com.example.network.ApiClient.apiService.onboardUser(
                        com.example.network.OnboardUserRequest(
                            fullName = firebaseUser.displayName,
                            phoneNumber = firebaseUser.phoneNumber
                        )
                    )
                } catch (ex: Exception) {
                    firebaseAuth.signOut()
                    return Result.failure(Exception(com.example.common.UserErrorMapper.fromException(ex, "Sign in failed.")))
                }

                if (!onboardResponse.isSuccessful) {
                    val errMsg = parseApiErrorMessage(onboardResponse.errorBody()?.string(), "Sign in failed.")
                    firebaseAuth.signOut()
                    return Result.failure(Exception(com.example.common.UserErrorMapper.sanitize(errMsg, "Sign in failed.")))
                }

                val dto = onboardResponse.body()?.data ?: run {
                    firebaseAuth.signOut()
                    return Result.failure(Exception("Sign in failed."))
                }

                val nowMs = System.currentTimeMillis()
                return Result.success(
                    User(
                        uid = dto.uid ?: firebaseUser.uid,
                        fullName = dto.fullName ?: (firebaseUser.displayName ?: email.substringBefore("@")),
                        idNumber = dto.idNumber ?: "",
                        phoneNumber = dto.phoneNumber ?: (firebaseUser.phoneNumber ?: ""),
                        email = dto.email ?: email,
                        role = dto.role ?: "Member",
                        status = dto.status ?: "Active",
                        isDeleted = dto.isDeleted ?: false,
                        createdAt = dto.createdAt ?: nowMs,
                        lastLogin = dto.lastLogin ?: nowMs
                    )
                )
            }

            val user = userDoc.toObject(User::class.java) ?: run {
                firebaseAuth.signOut()
                return Result.failure(Exception("Sign in failed."))
            }

            if (user.isRemovedUser) {
                firebaseAuth.signOut()
                return Result.failure(Exception("Account removed."))
            }

            // 4. Update only lastLogin timestamp (never overwrite role/status from client)
            val nowMs = System.currentTimeMillis()
            val updatedUser = user.copy(lastLogin = nowMs)
            try {
                withTimeout(8000L) {
                    firestore.collection("users")
                        .document(firebaseUser.uid)
                        .update("lastLogin", nowMs)
                        .await()
                }
            } catch (ex: Exception) {
                // Non-blocking warning since profile login has succeeded
            }

            Result.success(updatedUser)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun sendPasswordResetEmail(email: String): Result<Unit> {
        return try {
            withTimeout(8000L) {
                firebaseAuth.sendPasswordResetEmail(email).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun logout(): Result<Unit> {
        return try {
            firebaseAuth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun getCurrentUser(): User? {
        val firebaseUser = firebaseAuth.currentUser ?: return null
        return try {
            val userDoc = withTimeout(5000L) {
                firestore.collection("users")
                    .document(firebaseUser.uid)
                    .get()
                    .await()
            }
            val user = userDoc.toObject(User::class.java)
            if (user == null || user.isRemovedUser) null else user
        } catch (e: Exception) {
            null
        }
    }
}
