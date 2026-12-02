package com.example.data

import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class GameRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun ensureProfileInitialized(userId: String, defaultDisplayName: String): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = defaultDisplayName.trim().ifBlank { "Metro Runner" }.take(50)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "highScore" to 0L,
                    "totalCoins" to 100L,
                    "totalDistanceMeters" to 0L,
                    "totalRuns" to 0L,
                    "selectedRunnerId" to "bolt",
                    "selectedBoardId" to "cyan_blade",
                    "unlockedRunners" to listOf("bolt"),
                    "unlockedBoards" to listOf("cyan_blade"),
                    "magnetLevel" to 1L,
                    "jetpackLevel" to 1L,
                    "multiplierLevel" to 1L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeProfile(userId: String): Flow<PlayerProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val docPath = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(PlayerProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                    }
                    throw error
                }
        )
    }

    fun observeRecentRuns(userId: String): Flow<List<RunRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch." }
        val colPath = "users/$uid/runs"
        emitAll(
            db.collection("users").document(uid).collection("runs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(RunRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colPath)
                    }
                    throw error
                }
        )
    }

    suspend fun recordCompletedRun(
        userId: String,
        currentHighScore: Long,
        score: Long,
        distanceMeters: Long,
        coinsCollected: Long,
        runnerId: String,
        boardId: String,
        maxCombo: Long
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val safeScore = score.coerceIn(0L, 1_000_000_000L)
            val safeDistance = distanceMeters.coerceIn(0L, 100_000_000L)
            val safeCoins = coinsCollected.coerceIn(0L, 10_000_000L)
            val safeCombo = maxCombo.coerceIn(0L, 1_000_000L)
            val safeRunner = GameCatalog.runnerById(runnerId).id
            val safeBoard = GameCatalog.boardById(boardId).id

            val userRef = db.collection("users").document(uid)
            val runRef = userRef.collection("runs").document()
            val newHigh = maxOf(currentHighScore, safeScore)

            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "highScore" to newHigh,
                    "totalCoins" to FieldValue.increment(safeCoins),
                    "totalDistanceMeters" to FieldValue.increment(safeDistance),
                    "totalRuns" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                runRef,
                mapOf(
                    "userId" to uid,
                    "score" to safeScore,
                    "distanceMeters" to safeDistance,
                    "coinsCollected" to safeCoins,
                    "runnerId" to safeRunner,
                    "boardId" to safeBoard,
                    "maxCombo" to safeCombo,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlockOrEquipRunner(userId: String, profile: PlayerProfile, runner: RunnerSkin): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userRef = db.collection("users").document(uid)
            val alreadyUnlocked = profile.unlockedRunners.contains(runner.id)
            if (alreadyUnlocked) {
                userRef.update(
                    mapOf(
                        "selectedRunnerId" to runner.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(profile.totalCoins >= runner.cost) { "Not enough coins to unlock ${runner.name}." }
                val updatedList = (profile.unlockedRunners + runner.id).distinct().take(10)
                userRef.update(
                    mapOf(
                        "totalCoins" to (profile.totalCoins - runner.cost),
                        "selectedRunnerId" to runner.id,
                        "unlockedRunners" to updatedList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun unlockOrEquipBoard(userId: String, profile: PlayerProfile, board: HoverboardSkin): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val userRef = db.collection("users").document(uid)
            val alreadyUnlocked = profile.unlockedBoards.contains(board.id)
            if (alreadyUnlocked) {
                userRef.update(
                    mapOf(
                        "selectedBoardId" to board.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                require(profile.totalCoins >= board.cost) { "Not enough coins to unlock ${board.name}." }
                val updatedList = (profile.unlockedBoards + board.id).distinct().take(10)
                userRef.update(
                    mapOf(
                        "totalCoins" to (profile.totalCoins - board.cost),
                        "selectedBoardId" to board.id,
                        "unlockedBoards" to updatedList,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upgradePowerUp(userId: String, profile: PlayerProfile, type: UpgradeType): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val currentLevel = when (type) {
                UpgradeType.MAGNET -> profile.magnetLevel
                UpgradeType.JETPACK -> profile.jetpackLevel
                UpgradeType.MULTIPLIER -> profile.multiplierLevel
            }
            require(currentLevel < 5L) { "${type.title} is already at max level." }
            val cost = GameCatalog.upgradeCost(type, currentLevel)
            require(profile.totalCoins >= cost) { "Not enough coins for upgrade." }

            val fieldName = when (type) {
                UpgradeType.MAGNET -> "magnetLevel"
                UpgradeType.JETPACK -> "jetpackLevel"
                UpgradeType.MULTIPLIER -> "multiplierLevel"
            }

            db.collection("users").document(uid).update(
                mapOf(
                    "totalCoins" to (profile.totalCoins - cost),
                    fieldName to (currentLevel + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }
}
