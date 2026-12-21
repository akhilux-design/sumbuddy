package com.expenses.app.data.db

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ReadNotification
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.groups.data.GroupEntity
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.ImportEntity
import com.expenses.app.groups.data.ImportState
import com.expenses.app.groups.data.LinkPriorEntity
import com.expenses.app.groups.data.SyncState
import com.expenses.app.lend.LendPerson
import com.expenses.app.lend.Loan
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.LoanRepayment
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Test installs have version 1 to 8 databases: the moves to version 2 (splitting), 3 (undo a join, owner label,
 * refused changes), 4 (link priors), 5 (Splitwise imports), 6 (Family), 7 (card bill reminders), 8 (card bills
 * marked as paid), 9 (categories of the person's own), 10 (money lent to friends) and 11 (1.0.0) must keep every row
 * as it was.
 *
 * The version 1 database is built from its exported schema (app/schemas, exactly what Room made for version 1), then
 * opened by the app's [AppDatabase]: Room runs the migrations and then checks every table, column, index and foreign
 * key against the current version, and fails the open if anything differs. Room's MigrationTestHelper does the same but reads
 * the schemas from test assets, which Robolectric does not see.
 */
@RunWith(RobolectricTestRunner::class)
class DatabaseMigrationTest {
    private val context = RuntimeEnvironment.getApplication()
    private val name = "migration-test.db"

    @After fun delete() {
        context.deleteDatabase(name)
    }

    /** Makes a database file of [version] from its exported schema, with Room's identity table. */
    private fun createFromSchema(version: Int, rows: SQLiteDatabase.() -> Unit) {
        val folder = File(System.getProperty("room.schemas") ?: "schemas", AppDatabase::class.java.name)
        val schema = Json.parseToJsonElement(File(folder, "$version.json").readText()).jsonObject["database"]!!.jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in schema["entities"]!!.jsonArray.map { it.jsonObject }) {
                val table = entity.text("tableName")
                db.execSQL(entity.text("createSql").replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", table)) }
            }
            schema["setupQueries"]!!.jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.version = version
            db.rows()
        }
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun SQLiteDatabase.version1Rows() {
        execSQL(
            "INSERT INTO accounts (id, bank, type, last4, upiId, displayName, tracked, firstSeenAt) " +
                "VALUES (1, 'HDFC Bank', 'CREDIT_CARD', '4521', NULL, 'Work card', 1, 1700000000000)",
        )
        execSQL(
            "INSERT INTO expenses (id, amountMinor, currency, direction, counterparty, counterpartyVpa, category, occurredAt, " +
                "source, status, paidWith, accountId, referenceId, smsId, smsSender, smsReceivedAt, originalMessage, note, " +
                "myShareMinor, scope, lowConfidence) VALUES (7, 45000, 'INR', 'DEBIT', 'Swiggy', NULL, 'FOOD', 1763290000000, " +
                "'SMS', 'ADDED', 'CARD', 1, '123456789012', 42, 'VM-HDFCBK', 1763290000000, 'Rs.450 spent on card 4521', " +
                "'team lunch', 45000, 'ME', 0)",
        )
        execSQL(
            "INSERT INTO card_bills (id, accountId, bank, cardLast4, totalDueMinor, minimumDueMinor, dueDate, receivedAt, smsId) " +
                "VALUES (3, 1, 'HDFC Bank', '4521', 1250000, 62500, 20420, 1763290000000, 43)",
        )
        execSQL("INSERT INTO category_rules (merchantKey, category) VALUES ('swiggy', 'FOOD')")
        execSQL("INSERT INTO read_sms (smsId, receivedAt, sender, readAt, outcome) VALUES (42, 1763290000000, 'VM-HDFCBK', 1763290001000, 'PAYMENT')")
        execSQL("INSERT INTO review_items (id, smsId, sender, body, receivedAt, hint, resolved) VALUES (5, 44, 'AD-SBIINB', 'text', 1763290000000, NULL, 0)")
    }

    private fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()

    @Test fun everyVersion1RowSurvivesTheMoveToVersion2() = runTest {
        createFromSchema(1) { version1Rows() }
        val db = open()
        try {
            val old = db.expenseDao().get(7)!!
            assertEquals(45_000L, old.amountMinor)
            assertEquals("Swiggy", old.counterparty)
            assertEquals("team lunch", old.note)
            assertEquals("Rs.450 spent on card 4521", old.originalMessage)
            assertEquals(45_000L, old.myShareMinor)
            assertEquals(1L, old.accountId)
            assertEquals(Category.FOOD, old.category)
            assertEquals(ExpenseSource.SMS, old.source)
            assertEquals(ExpenseStatus.ADDED, old.status)
            assertNull(old.groupExpenseId)
            assertEquals("Work card", db.accountDao().get(1)!!.displayName)
            assertEquals(Category.FOOD, db.categoryRuleDao().get("swiggy")!!.category)
            assertEquals(1, db.reviewDao().get(5)?.let { 1 } ?: 0)
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM card_bills").use { assertTrue(it.moveToFirst() && it.getInt(0) == 1) }
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM read_sms").use { assertTrue(it.moveToFirst() && it.getInt(0) == 1) }
        } finally {
            db.close()
        }
    }

    @Test fun theMigratedDatabaseTakesNewRowsAndGroups() = runTest {
        createFromSchema(1) { version1Rows() }
        val db = open()
        try {
            val old = db.expenseDao().get(7)!!
            // New rows get ids after the old ones; the link to a group expense is unique.
            val added = db.expenseDao().insert(old.copy(id = 0, smsId = 99, groupExpenseId = "e0000000-0000-4000-8000-000000000001"))
            assertTrue(added > 7)
            assertEquals(added, db.expenseDao().findByGroupExpense("e0000000-0000-4000-8000-000000000001")!!.id)
            db.groupDao().upsertGroup(
                GroupEntity("b0000000-0000-4000-8000-000000000001", GroupKind.GROUP, "Flat 302", null, "m", 0, 0, false, SyncState.SYNCED, Instant.EPOCH),
            )
            assertEquals(1, db.groupDao().allGroups().size)
        } finally {
            db.close()
        }
    }

    @Test fun version2GroupsKeepTheirRowsInVersion3() = runTest {
        createFromSchema(2) {
            version1Rows()
            execSQL(
                "INSERT INTO grp_groups (id, kind, name, ownerUserId, myMemberId, version, latestVersion, loadFailed, syncState, createdAt) " +
                    "VALUES ('b0000000-0000-4000-8000-000000000001', 'GROUP', 'Flat 302', 'u1', 'm1', 4, 4, 0, 'SYNCED', 1700000000000)",
            )
            execSQL(
                "INSERT INTO grp_members (id, groupId, userId, name, phone, upiId, onApp, removed, version) " +
                    "VALUES ('m2', 'b0000000-0000-4000-8000-000000000001', NULL, 'Priya', '+919000000001', NULL, 0, 0, 2)",
            )
        }
        val db = open()
        try {
            val group = db.groupDao().getGroup("b0000000-0000-4000-8000-000000000001")!!
            assertEquals("Flat 302", group.name)
            assertEquals(4L, group.version)
            assertNull(group.ownerMemberId)
            val member = db.groupDao().getMember("m2")!!
            assertEquals("Priya", member.name)
            assertEquals("+919000000001", member.phone)
            assertNull(member.joinedAt)
            assertNull(member.undoUntil)
            assertNull(member.placeName)
            assertEquals(45_000L, db.expenseDao().get(7)!!.amountMinor)
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM grp_rejected").use { assertTrue(it.moveToFirst() && it.getInt(0) == 0) }
        } finally {
            db.close()
        }
    }

    @Test fun version3RowsStayInVersion4AndLinkPriorsGoWithTheirGroup() = runTest {
        createFromSchema(3) {
            version1Rows()
            execSQL(
                "INSERT INTO grp_groups (id, kind, name, ownerUserId, ownerMemberId, myMemberId, version, latestVersion, loadFailed, syncState, createdAt) " +
                    "VALUES ('b0000000-0000-4000-8000-000000000001', 'GROUP', 'Flat 302', 'u1', 'm1', 'm1', 4, 4, 0, 'SYNCED', 1700000000000)",
            )
            execSQL(
                "INSERT INTO grp_members (id, groupId, userId, name, phone, upiId, onApp, removed, version, joinedAt, undoUntil, placeName) " +
                    "VALUES ('m2', 'b0000000-0000-4000-8000-000000000001', 'u2', 'Vikram', NULL, NULL, 1, 0, 3, 1700000000000, 1700604800000, 'Priya')",
            )
        }
        val db = open()
        try {
            assertEquals("Flat 302", db.groupDao().getGroup("b0000000-0000-4000-8000-000000000001")!!.name)
            assertEquals("Priya", db.groupDao().getMember("m2")!!.placeName)
            assertNull(db.groupDao().getLinkPrior("f1"))
            db.groupDao().upsertLinkPrior(LinkPriorEntity("f1", "b0000000-0000-4000-8000-000000000001", 7, ExpenseStatus.DETECTED))
            assertEquals(ExpenseStatus.DETECTED, db.groupDao().getLinkPrior("f1")!!.status)
            db.groupDao().deleteGroup("b0000000-0000-4000-8000-000000000001")
            assertNull(db.groupDao().getLinkPrior("f1"))
        } finally {
            db.close()
        }
    }

    @Test fun version4RowsStayInVersion5AndImportsAreKeptApartFromGroups() = runTest {
        createFromSchema(4) {
            version1Rows()
            execSQL(
                "INSERT INTO grp_groups (id, kind, name, ownerUserId, ownerMemberId, myMemberId, version, latestVersion, loadFailed, syncState, createdAt) " +
                    "VALUES ('b0000000-0000-4000-8000-000000000001', 'GROUP', 'Flat 302', 'u1', 'm1', 'm1', 4, 4, 0, 'SYNCED', 1700000000000)",
            )
            execSQL(
                "INSERT INTO grp_outbox (idempotencyKey, groupId, entityKind, entityId, op, method, path, bodyJson, restoreJson, createdAt, attempts, failures, lastErrorCode) " +
                    "VALUES ('k1', 'b0000000-0000-4000-8000-000000000001', 'GROUP', 'b0000000-0000-4000-8000-000000000001', 'UPDATE', 'PATCH', '/v1/groups/b0000000-0000-4000-8000-000000000001', '{}', NULL, 1700000000000, 0, 0, NULL)",
            )
            execSQL("INSERT INTO grp_link_priors (groupExpenseId, groupId, expenseId, status) VALUES ('f1', 'b0000000-0000-4000-8000-000000000001', 7, 'DETECTED')")
        }
        val db = open()
        try {
            assertEquals("Flat 302", db.groupDao().getGroup("b0000000-0000-4000-8000-000000000001")!!.name)
            assertEquals(ExpenseStatus.DETECTED, db.groupDao().getLinkPrior("f1")!!.status)
            assertEquals(1, db.outboxDao().all().size)
            assertEquals(45_000L, db.expenseDao().get(7)!!.amountMinor)
            val extras = db.groupExtrasDao()
            assertNull(extras.importOf("b0000000-0000-4000-8000-000000000001"))
            val row = ImportEntity(
                groupId = "b0000000-0000-4000-8000-000000000001", fileHash = "ab".repeat(32), groupName = "Flat 302", expenseCount = 46,
                itemCount = 48, sentItems = 0, state = ImportState.SENDING, createdAt = Instant.EPOCH,
            )
            extras.upsertImport(row)
            extras.addSentItems(row.groupId, 50)
            assertEquals(48, extras.importOf(row.groupId)!!.sentItems)
            assertEquals(row.groupId, extras.latestImportByHash("ab".repeat(32))!!.groupId)
            // No foreign key: a failed import's row outlives its group.
            extras.setImportState(row.groupId, ImportState.FAILED)
            db.groupDao().deleteGroup(row.groupId)
            assertEquals(ImportState.FAILED, extras.importOf(row.groupId)!!.state)
            assertNull(extras.latestImportByHash("ab".repeat(32)))
        } finally {
            db.close()
        }
    }

    @Test fun version5RowsStayInVersion6WithTheNewFamilyColumnsEmpty() = runTest {
        createFromSchema(5) {
            version1Rows()
            execSQL(
                "INSERT INTO grp_groups (id, kind, name, ownerUserId, ownerMemberId, myMemberId, version, latestVersion, loadFailed, syncState, createdAt) " +
                    "VALUES ('b0000000-0000-4000-8000-000000000001', 'GROUP', 'Flat 302', 'u1', 'm1', 'm1', 4, 4, 0, 'SYNCED', 1700000000000)",
            )
            execSQL(
                "INSERT INTO grp_members (id, groupId, userId, name, phone, upiId, onApp, removed, version, joinedAt, undoUntil, placeName) " +
                    "VALUES ('m1', 'b0000000-0000-4000-8000-000000000001', 'u1', 'Arjun', NULL, NULL, 1, 0, 1, NULL, NULL, NULL)",
            )
            execSQL(
                "INSERT INTO grp_expenses (id, groupId, description, category, amountMinor, occurredOn, paidByMemberId, splitMethod, auto, " +
                    "createdByMemberId, updatedByMemberId, updatedAt, deleted, version, syncState) VALUES ('f1', " +
                    "'b0000000-0000-4000-8000-000000000001', 'Swiggy', 'FOOD', 45000, 20408, 'm1', 'EQUAL', 0, 'm1', 'm1', 1700000000000, 0, 4, 'SYNCED')",
            )
            execSQL("INSERT INTO grp_expense_shares (expenseId, memberId, shareMinor, input) VALUES ('f1', 'm1', 45000, NULL)")
            execSQL(
                "INSERT INTO grp_imports (groupId, fileHash, groupName, expenseCount, itemCount, sentItems, state, createdAt) " +
                    "VALUES ('b0000000-0000-4000-8000-000000000001', 'hash', 'Flat 302', 46, 48, 48, 'DONE', 1700000000000)",
            )
            execSQL("UPDATE expenses SET groupExpenseId = 'f1', myShareMinor = 15000, scope = 'FAMILY' WHERE id = 7")
        }
        val db = open()
        try {
            val old = db.expenseDao().get(7)!!
            assertEquals(45_000L, old.amountMinor)
            assertEquals(15_000L, old.myShareMinor)
            assertEquals("f1", old.groupExpenseId)
            assertEquals(ExpenseScope.FAMILY, old.scope)
            assertEquals("team lunch", old.note)
            assertNull(old.familyExpenseId)
            val rule = db.categoryRuleDao().get("swiggy")!!
            assertEquals(Category.FOOD, rule.category)
            assertNull(rule.scope)
            assertEquals("Flat 302", db.groupDao().getGroup("b0000000-0000-4000-8000-000000000001")!!.name)
            assertEquals(45_000L, db.groupDao().getExpenseWithShares("f1")!!.shares.single().shareMinor)
            assertEquals(ImportState.DONE, db.groupExtrasDao().importOf("b0000000-0000-4000-8000-000000000001")!!.state)
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM card_bills").use { assertTrue(it.moveToFirst() && it.getInt(0) == 1) }
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM read_sms").use { assertTrue(it.moveToFirst() && it.getInt(0) == 1) }

            // The new column takes a link, one row per family expense; a rule takes a scope; a family is stored by name.
            db.expenseDao().update(old.copy(groupExpenseId = null, myShareMinor = 45_000, familyExpenseId = "x1"))
            assertEquals(7L, db.expenseDao().findByFamilyExpense("x1")!!.id)
            val copy = old.copy(id = 0, smsId = 99, groupExpenseId = null, familyExpenseId = "x1")
            assertTrue(runCatching { db.expenseDao().insert(copy) }.exceptionOrNull() is SQLiteConstraintException)
            db.categoryRuleDao().upsert(CategoryRule("swiggy", Category.FOOD, ExpenseScope.FAMILY))
            assertEquals(ExpenseScope.FAMILY, db.categoryRuleDao().get("swiggy")!!.scope)
            db.groupDao().upsertGroup(
                GroupEntity("b0000000-0000-4000-8000-000000000031", GroupKind.FAMILY, "Home", "u1", "m9", 1, 1, false, SyncState.SYNCED, Instant.EPOCH),
            )
            assertEquals(GroupKind.FAMILY, db.groupDao().familyGroup()!!.kind)
        } finally {
            db.close()
        }
    }

    @Test fun version6CardBillsStayInVersion7NotRemindedYet() = runTest {
        createFromSchema(6) { version1Rows() }
        val db = open()
        try {
            val bill = db.cardBillDao().get(3)!!
            assertEquals(1_250_000L, bill.totalDueMinor)
            assertEquals(1L, bill.accountId)
            assertEquals(43L, bill.smsId)
            assertNull(bill.remindedAt)
            assertEquals(45_000L, db.expenseDao().get(7)!!.amountMinor)

            // The new column takes when the reminder was posted.
            db.cardBillDao().setRemindedAt(3, Instant.ofEpochMilli(1_763_400_000_000))
            assertEquals(Instant.ofEpochMilli(1_763_400_000_000), db.cardBillDao().get(3)!!.remindedAt)
        } finally {
            db.close()
        }
    }

    @Test fun version7RowsStayInVersion8WithNoBillMarkedAndNoPaymentTiedToACard() = runTest {
        createFromSchema(7) {
            version1Rows()
            execSQL("UPDATE card_bills SET remindedAt = 1763400000000 WHERE id = 3")
        }
        val db = open()
        try {
            val bill = db.cardBillDao().get(3)!!
            assertEquals(1_250_000L, bill.totalDueMinor)
            assertEquals(Instant.ofEpochMilli(1_763_400_000_000), bill.remindedAt)
            assertNull(bill.markedPaidOn)
            val expense = db.expenseDao().get(7)!!
            assertEquals(45_000L, expense.amountMinor)
            assertEquals("team lunch", expense.note)
            assertNull(expense.paysCardLast4)
            assertEquals(false, expense.billMatchUndone)

            // The new columns take the person's mark, the card a payment names and an undone match.
            db.cardBillDao().setMarkedPaid(3, LocalDate.of(2026, 11, 18))
            assertEquals(LocalDate.of(2026, 11, 18), db.cardBillDao().get(3)!!.markedPaidOn)
            db.expenseDao().update(expense.copy(paysCardLast4 = "4521"))
            db.expenseDao().undoBillMatch(listOf(7))
            val changed = db.expenseDao().get(7)!!
            assertEquals("4521", changed.paysCardLast4)
            assertEquals(true, changed.billMatchUndone)
        } finally {
            db.close()
        }
    }

    @Test fun version8RowsStayInVersion9InTheirBuiltInCategories() = runTest {
        createFromSchema(8) {
            version1Rows()
            execSQL("UPDATE card_bills SET markedPaidOn = 20410 WHERE id = 3")
            execSQL("UPDATE expenses SET paysCardLast4 = '4521', billMatchUndone = 1 WHERE id = 7")
            execSQL("UPDATE category_rules SET scope = 'FAMILY' WHERE merchantKey = 'swiggy'")
        }
        val db = open()
        try {
            val expense = db.expenseDao().get(7)!!
            assertEquals(Category.FOOD, expense.category)
            assertNull(expense.customCategoryId)
            assertEquals("4521", expense.paysCardLast4)
            assertEquals(true, expense.billMatchUndone)
            assertEquals("team lunch", expense.note)
            assertEquals(LocalDate.ofEpochDay(20_410), db.cardBillDao().get(3)!!.markedPaidOn)
            assertEquals(CategoryRule("swiggy", Category.FOOD, ExpenseScope.FAMILY), db.categoryRuleDao().get("swiggy"))
            assertEquals(0, db.customCategoryDao().all().size)

            // The new table and columns take the person's own category, on rows and on rules.
            val pets = db.customCategoryDao().insert(CustomCategory(name = "Pets", icon = "heart"))
            db.expenseDao().setCategory(7, Category.OTHER, pets)
            db.categoryRuleDao().upsert(CategoryRule("supertails", Category.OTHER, null, pets))
            assertEquals(pets, db.expenseDao().get(7)!!.customCategoryId)
            assertEquals(pets, db.categoryRuleDao().get("supertails")!!.customCategoryId)
            assertEquals(1, db.customCategoryDao().expenseCount(pets))
        } finally {
            db.close()
        }
    }

    @Test fun version9RowsStayInVersion10AndTheLendTablesStartEmpty() = runTest {
        createFromSchema(9) {
            version1Rows()
            execSQL("INSERT INTO custom_categories (id, name, icon) VALUES (4, 'Pets', 'heart')")
            execSQL("UPDATE expenses SET category = 'OTHER', customCategoryId = 4 WHERE id = 7")
        }
        val db = open()
        try {
            val expense = db.expenseDao().get(7)!!
            assertEquals(ExpenseStatus.ADDED, expense.status)
            assertEquals(4L, expense.customCategoryId)
            assertEquals("team lunch", expense.note)
            assertEquals(45_000L, expense.myShareMinor)
            assertEquals("Pets", db.customCategoryDao().get(4)!!.name)
            val lend = db.lendDao()
            assertEquals(0, lend.people().size)
            assertEquals(0, lend.loans().size)
            assertEquals(0, lend.repayments().size)

            // The new tables take people, loans and repayments; the new status is stored by name.
            val now = Instant.ofEpochMilli(1_763_290_000_000)
            val rahul = lend.insertPerson(LendPerson(name = "Rahul", personKey = "name:rahul", createdAt = now))
            db.expenseDao().setStatus(7, ExpenseStatus.LENT)
            val loan = lend.insertLoan(
                Loan(personId = rahul, amountMinor = 45_000, lentOn = LocalDate.of(2026, 11, 16), expenseId = 7, priorStatus = ExpenseStatus.ADDED, createdAt = now),
            )
            lend.insertRepayment(LoanRepayment(loanId = loan, amountMinor = 20_000, paidOn = LocalDate.of(2026, 11, 17), createdAt = now))
            assertEquals(ExpenseStatus.LENT, db.expenseDao().get(7)!!.status)
            assertEquals(ExpenseStatus.ADDED, lend.loanOfPayment(7)!!.priorStatus)
            assertEquals(20_000L, lend.repaymentsOf(loan).single().amountMinor)
            // One loan per payment, one key per person, and a person with a loan cannot go.
            assertThrows(SQLiteConstraintException::class.java) {
                runBlocking { lend.insertLoan(Loan(personId = rahul, amountMinor = 1, lentOn = LocalDate.of(2026, 11, 16), expenseId = 7, createdAt = now)) }
            }
            assertThrows(SQLiteConstraintException::class.java) {
                runBlocking { lend.insertPerson(LendPerson(name = "rahul", personKey = "name:rahul", createdAt = now)) }
            }
            lend.deleteUnusedPeople()
            assertEquals(1, lend.people().size)
            // Deleting a loan takes its repayments (the foreign key cascades).
            lend.deleteLoan(loan)
            assertEquals(0, lend.repayments().size)
        } finally {
            db.close()
        }
    }

    @Test fun version10RowsStayInVersion11AndEveryNewFieldStartsEmpty() = runTest {
        createFromSchema(10) {
            version1Rows()
            execSQL("INSERT INTO lend_people (id, name, personKey, createdAt) VALUES (1, 'Rahul', 'name:rahul', 1763290000000)")
            execSQL("UPDATE expenses SET status = 'LENT' WHERE id = 7")
            execSQL(
                "INSERT INTO lend_loans (id, personId, amountMinor, lentOn, note, expenseId, priorStatus, createdAt) " +
                    "VALUES (1, 1, 45000, 20773, NULL, 7, 'ADDED', 1763290000000)",
            )
            execSQL(
                "INSERT INTO lend_loans (id, personId, amountMinor, lentOn, note, expenseId, priorStatus, createdAt) " +
                    "VALUES (2, 1, 10000, 20773, 'cash', NULL, NULL, 1763290000000)",
            )
            execSQL(
                "INSERT INTO lend_repayments (id, loanId, amountMinor, paidOn, creditExpenseId, createdAt) " +
                    "VALUES (1, 1, 20000, 20774, NULL, 1763290000000)",
            )
        }
        val db = open()
        try {
            // Old rows: as they were, every new field empty.
            val expense = db.expenseDao().get(7)!!
            assertEquals(ExpenseStatus.LENT, expense.status)
            assertEquals("INR", expense.currency)
            assertNull(expense.notificationApp)
            assertNull(expense.photoFile)
            assertNull(expense.movedTo)
            assertNull(expense.statusBeforeMove)
            val lend = db.lendDao()
            val loans = lend.loans().associateBy { it.id }
            assertEquals(setOf(1L, 2L), loans.keys)
            loans.values.forEach { loan ->
                assertEquals(LoanDirection.LENT, loan.direction)
                assertEquals("INR", loan.currency)
                assertNull(loan.fromDebitId)
            }
            assertEquals(ExpenseStatus.ADDED, loans.getValue(1).priorStatus)
            assertEquals(LocalDate.of(2026, 11, 16), loans.getValue(1).lentOn)
            assertNull(loans.getValue(2).priorStatus)
            assertNull(lend.repayments().single().priorStatus)
            assertEquals(LocalDate.of(2026, 11, 17), lend.repayments().single().paidOn)
            assertEquals(emptyList<Any>(), db.readNotificationDao().observeCounts().first())
            assertEquals(ReadOutcome.PAYMENT, db.readSmsDao().observeCounts().first().single().outcome)

            // New values round-trip, stored by name.
            db.expenseDao().setStatus(7, ExpenseStatus.GAVE_BACK)
            assertEquals(ExpenseStatus.GAVE_BACK, db.expenseDao().get(7)!!.status)
            db.expenseDao().setMoved(7, "USD", ExpenseStatus.ADDED)
            val moved = db.expenseDao().get(7)!!
            assertEquals(ExpenseStatus.MOVED, moved.status)
            assertEquals("USD", moved.movedTo)
            assertEquals(ExpenseStatus.ADDED, moved.statusBeforeMove)
            db.expenseDao().update(moved.copy(photoFile = "p-1.jpg", notificationApp = "com.phonepe.app"))
            assertEquals("p-1.jpg", db.expenseDao().get(7)!!.photoFile)
            assertEquals("com.phonepe.app", db.expenseDao().get(7)!!.notificationApp)
            val now = Instant.ofEpochMilli(1_763_290_000_000)
            val borrowed = lend.insertLoan(
                Loan(
                    personId = 1, amountMinor = 5_000, lentOn = LocalDate.of(2026, 11, 18), createdAt = now,
                    direction = LoanDirection.BORROWED, currency = "USD", fromDebitId = 7,
                ),
            )
            assertEquals(LoanDirection.BORROWED, lend.loan(borrowed)!!.direction)
            assertEquals("USD", lend.loan(borrowed)!!.currency)
            assertEquals(borrowed, lend.loanFromDebit(7)!!.id)
            val part = lend.insertRepayment(
                LoanRepayment(loanId = borrowed, amountMinor = 1_000, paidOn = LocalDate.of(2026, 11, 19), createdAt = now, priorStatus = ExpenseStatus.DETECTED),
            )
            assertEquals(ExpenseStatus.DETECTED, lend.repayment(part)!!.priorStatus)
            val read = ReadNotification(
                packageName = "com.phonepe.app", postKey = "a1", slotKey = "s1", factsKey = null, postedAt = now, readAt = now,
                outcome = ReadOutcome.UNREADABLE,
            )
            db.readNotificationDao().insert(read)
            assertTrue(db.readNotificationDao().exists("com.phonepe.app", "a1"))
            assertEquals(ReadOutcome.UNREADABLE, db.readNotificationDao().observeCounts().first().single().outcome)
            assertThrows(SQLiteConstraintException::class.java) { runBlocking { db.readNotificationDao().insert(read) } }
            // One loan per payment still.
            assertThrows(SQLiteConstraintException::class.java) {
                runBlocking { lend.insertLoan(Loan(personId = 1, amountMinor = 1, lentOn = LocalDate.of(2026, 11, 16), expenseId = 7, createdAt = now)) }
            }
        } finally {
            db.close()
        }
    }

    @Test fun anEmptyVersion1DatabaseMigrates() = runTest {
        createFromSchema(1) {}
        val db = open()
        try {
            assertEquals(0, db.groupDao().allGroups().size)
            assertEquals(0, db.outboxDao().all().size)
        } finally {
            db.close()
        }
    }
}
