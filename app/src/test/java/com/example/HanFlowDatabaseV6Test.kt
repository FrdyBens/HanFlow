package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.core.CoreLearningRepository
import com.example.data.core.CoreWordSeed
import com.example.data.core.FailureTag
import com.example.data.db.HanFlowDatabase
import com.example.data.db.LocalRawTelemetryEntity
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HanFlowDatabaseV6Test {

    private lateinit var db: HanFlowDatabase
    private lateinit var repo: CoreLearningRepository

    @Before
    fun setup() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HanFlowDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()
        repo = CoreLearningRepository(
            coreWordDao = db.coreWordDao(),
            failureProfileDao = db.failureProfileDao(),
            telemetryDao = db.localRawTelemetryDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun ensureSeeded_isIdempotentAndPopulates150Words() = runTest {
        repo.ensureSeeded()
        repo.ensureSeeded()
        assertEquals(150, db.coreWordDao().count())
    }

    @Test
    fun recordWordAttempt_updatesMasteryAndFailureProfile() = runTest {
        repo.ensureSeeded()

        val afterMiss = repo.recordWordAttempt(
            wordId = "obj_book",
            sessionId = "sess_1",
            mode = "combinatorial",
            isCorrect = false,
            responseMs = 7000L,
            backspaceCount = 5,
            failureTags = listOf(FailureTag.WRONG_PARTICLE)
        )
        assertNotNull(afterMiss)
        assertEquals(CoreWordSeed.STATE_LEARNING, afterMiss?.masteryState)

        val profile = db.failureProfileDao().getByWordId("obj_book")
        assertNotNull(profile)
        assertEquals(1, profile?.wrongParticleCount)
        assertEquals(1, profile?.hesitationCount)
        assertEquals(1, profile?.backspaceSpikeCount)
    }

    @Test
    fun pruneTelemetry_enforces30DayAgeCapAnd5000RowCap() = runTest {
        val now = 1_800_000_000_000L
        val oldTs = now - TimeUnit.DAYS.toMillis(31)

        // Insert 1 stale row (31 days old)
        db.localRawTelemetryDao().insert(
            LocalRawTelemetryEntity(
                wordId = "obj_book",
                sessionId = "old",
                mode = "typing",
                eventType = "backspace",
                createdAtMs = oldTs
            )
        )

        // Bulk insert 5,020 recent rows inside SQLite directly for speed
        val sdb = db.openHelper.writableDatabase
        sdb.beginTransaction()
        try {
            val stmt = sdb.compileStatement(
                "INSERT INTO local_raw_telemetry (wordId, sessionId, mode, eventType, numericValue, errorTag, isCorrect, payloadJson, createdAtMs) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)"
            )
            for (i in 0 until 5_020) {
                stmt.bindString(1, "obj_book")
                stmt.bindString(2, "sess_bulk")
                stmt.bindString(3, "typing")
                stmt.bindString(4, "typing_add")
                stmt.bindDouble(5, i.toDouble())
                stmt.bindString(6, "")
                stmt.bindLong(7, 1L)
                stmt.bindString(8, "{}")
                stmt.bindLong(9, now - (5_020 - i))
                stmt.executeInsert()
                stmt.clearBindings()
            }
            sdb.setTransactionSuccessful()
        } finally {
            sdb.endTransaction()
        }

        assertEquals(5_021, db.localRawTelemetryDao().count())

        val (deletedByAge, deletedByCap) = repo.pruneTelemetry(nowMs = now)
        assertEquals(1, deletedByAge)
        assertEquals(20, deletedByCap)
        assertTrue(db.localRawTelemetryDao().count() <= CoreLearningRepository.MAX_TELEMETRY_ROWS)
        assertEquals(5_000, db.localRawTelemetryDao().count())
    }
}
