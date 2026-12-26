/*   This file is part of My Expenses.
 *   My Expenses is free software: you can redistribute it and/or modify
 *   it under the terms of the GNU General Public License as published by
 *   the Free Software Foundation, either version 3 of the License, or
 *   (at your option) any later version.
 *
 *   My Expenses is distributed in the hope that it will be useful,
 *   but WITHOUT ANY WARRANTY; without even the implied warranty of
 *   MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *   GNU General Public License for more details.
 *
 *   You should have received a copy of the GNU General Public License
 *   along with My Expenses.  If not, see <http://www.gnu.org/licenses/>.
 */

package org.totschnig.myexpenses.provider

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.database.SQLException
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase.CONFLICT_IGNORE
import android.database.sqlite.SQLiteDatabase.CONFLICT_NONE
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Environment
import android.provider.CalendarContract.Events
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQueryBuilder
import org.totschnig.myexpenses.MyApplication
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.db2.entities.Template
import org.totschnig.myexpenses.db2.updateCustomAppUri
import org.totschnig.myexpenses.model.CommodityType
import org.totschnig.myexpenses.model.CrStatus
import org.totschnig.myexpenses.model.CurrencyContext
import org.totschnig.myexpenses.model.CurrencyEnum
import org.totschnig.myexpenses.model.Grouping
import org.totschnig.myexpenses.model.PreDefinedPaymentMethod
import org.totschnig.myexpenses.model.generateUuid
import org.totschnig.myexpenses.model2.PAYMENT_METHOD_EXPENSE
import org.totschnig.myexpenses.model2.PAYMENT_METHOD_INCOME
import org.totschnig.myexpenses.model2.PAYMENT_METHOD_NEUTRAL
import org.totschnig.myexpenses.preference.PrefHandler
import org.totschnig.myexpenses.preference.PrefKey

import org.totschnig.myexpenses.sync.json.TransactionChange
import org.totschnig.myexpenses.util.ColorUtils.MAIN_COLORS
import org.totschnig.myexpenses.util.PermissionHelper.PermissionGroup.CALENDAR
import org.totschnig.myexpenses.util.PictureDirHelper
import org.totschnig.myexpenses.util.Utils
import org.totschnig.myexpenses.util.crashreporting.CrashHandler
import timber.log.Timber
import java.io.File
import java.util.Locale

open class TransactionDatabase(context: Context, prefHandler: PrefHandler) :
    BaseTransactionDatabase(context, prefHandler) {

  /**
   * SQL statement for expenses TABLE
   * both transactions and transfers are stored in this table
   * for transfers there are two rows (one per account) which
   * are linked by KEY_TRANSFER_PEER
   * for normal transactions KEY_TRANSFER_PEER is set to NULL
   * split parts are linked with their parents through KEY_PARENTID
   * KEY_STATUS has STATUS_EXPORTED if transaction is exported, and
   * STATUS_UNCOMMITTED for transactions that are created during editing of splits
   * KEY_CR_STATUS stores cleared/reconciled
   */
  private val DATABASE_CREATE =
      "CREATE TABLE " + TABLE_TRANSACTIONS + "( " +
          KEY_ROWID + " integer primary key autoincrement, " +
          KEY_COMMENT + " text, " +
          KEY_DATE + " datetime not null, " +
          KEY_VALUE_DATE + " datetime not null, " +
          KEY_AMOUNT + " integer not null, " +
          KEY_CATID + " integer references " + TABLE_CATEGORIES + "(" + KEY_ROWID + "), " +
          KEY_ACCOUNTID + " integer not null references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE," +
          KEY_PAYEEID + " integer references " + TABLE_PAYEES + "(" + KEY_ROWID + "), " +
          KEY_TRANSFER_PEER + " integer references " + TABLE_TRANSACTIONS + "(" + KEY_ROWID + "), " +
          KEY_TRANSFER_ACCOUNT + " integer references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ")," +
          KEY_METHODID + " integer references " + TABLE_METHODS + "(" + KEY_ROWID + ")," +
          KEY_PARENTID + " integer references " + TABLE_TRANSACTIONS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_STATUS + " integer default 0, " +
          KEY_CR_STATUS + " text not null check (" + KEY_CR_STATUS + " in (" + CrStatus.JOIN + ")) default '" + CrStatus.RECONCILED.name + "'," +
          KEY_REFERENCE_NUMBER + " text, " +
          KEY_UUID + " text, " +
          KEY_ORIGINAL_AMOUNT + " integer, " +
          KEY_ORIGINAL_CURRENCY + " text, " +
          KEY_DEBT_ID + " integer references " + TABLE_DEBTS + "(" + KEY_ROWID + ") ON DELETE SET NULL);";

  

  private val SYNC_STATE_CREATE =
      "CREATE TABLE " + TABLE_SYNC_STATE + " (" +
          KEY_STATUS + " integer );";

  private val ACCOUNTS_UUID_INDEX_CREATE = "CREATE UNIQUE INDEX accounts_uuid ON " +
      TABLE_ACCOUNTS + "(" + KEY_UUID + ")";

  private val ACCOUNT_EXCHANGE_RATES_CREATE =
      "CREATE TABLE " + TABLE_ACCOUNT_EXCHANGE_RATES + " (" +
          KEY_ACCOUNTID + " integer not null references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE," +
          KEY_CURRENCY_SELF + " text not null, " +
          KEY_CURRENCY_OTHER + " text not null, " +
          KEY_EXCHANGE_RATE + " real not null, " +
          "UNIQUE (" + KEY_ACCOUNTID + "," + KEY_CURRENCY_SELF + "," + KEY_CURRENCY_OTHER + "));";

  /**
   * SQL statement for categories TABLE
   * Table definition reflects format of Grisbis categories
   * Main categories have parent_id 0
   * usages counts how often the cat is selected
   */
  private val CATEGORIES_CREATE =
      "CREATE TABLE " + TABLE_CATEGORIES + " (" +
          KEY_ROWID + " integer primary key autoincrement, " +
          KEY_LABEL + " text not null, " +
          KEY_LABEL_NORMALIZED + " text," +
          KEY_PARENTID + " integer references " + TABLE_CATEGORIES + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_USAGES + " integer default 0, " +
          KEY_LAST_USED + " datetime, " +
          KEY_COLOR + " integer, " +
          KEY_ICON + " string, " + //TODO migrate to text
          KEY_UUID + " text, " +
          KEY_TYPE + " integer, " +
          "UNIQUE (" + KEY_LABEL + "," + KEY_PARENTID + "));";

  private val CATEGORY_UUID_INDEX_CREATE = "CREATE UNIQUE INDEX categories_uuid ON " +
      TABLE_CATEGORIES + "(" + KEY_UUID + ")";

  private val PAYMENT_METHODS_CREATE =
      "CREATE TABLE " + TABLE_METHODS + " (" +
          KEY_ROWID + " integer primary key autoincrement, " +
          KEY_LABEL + " text not null, " +
          KEY_IS_NUMBERED + " boolean default 0, " +
          KEY_TYPE + " integer " +
          "check (" + KEY_TYPE + " in (" +
          PAYMENT_METHOD_EXPENSE + "," +
          PAYMENT_METHOD_NEUTRAL + "," +
          PAYMENT_METHOD_INCOME + ")) default 0, " +
          KEY_ICON + " text);";

  private val ACCOUNTTYE_METHOD_CREATE =
      "CREATE TABLE " + TABLE_ACCOUNTTYES_METHODS + " (" +
          KEY_TYPE + " integer references " + TABLE_ACCOUNT_TYPES + "(" + KEY_ROWID + "), " +
          KEY_METHODID + " integer references " + TABLE_METHODS + "(" + KEY_ROWID + "), " +
          "primary key (" + KEY_TYPE + "," + KEY_METHODID + "));";

  /**
   * {@link KEY_PLANID} references an event in com.android.providers.calendar
   */
  private val TEMPLATE_CREATE =
      "CREATE TABLE " + TABLE_TEMPLATES + " ( " +
          KEY_ROWID + " integer primary key autoincrement, " +
          KEY_COMMENT + " text, " +
          KEY_AMOUNT + " integer not null, " +
          KEY_CATID + " integer references " + TABLE_CATEGORIES + "(" + KEY_ROWID + "), " +
          KEY_ACCOUNTID + " integer not null references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE," +
          KEY_PAYEEID + " integer references " + TABLE_PAYEES + "(" + KEY_ROWID + "), " +
          KEY_TRANSFER_ACCOUNT + " integer references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE," +
          KEY_METHODID + " integer references " + TABLE_METHODS + "(" + KEY_ROWID + "), " +
          KEY_TITLE + " text not null, " +
          KEY_USAGES + " integer default 0, " +
          KEY_PLANID + " integer, " +
          KEY_PLAN_EXECUTION + " boolean default 0, " +
          KEY_UUID + " text, " +
          KEY_LAST_USED + " datetime, " +
          KEY_PARENTID + " integer references " + TABLE_TEMPLATES + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_STATUS + " integer default 0, " +
          KEY_PLAN_EXECUTION_ADVANCE + " integer default 0, " +
          KEY_DEFAULT_ACTION + " text not null check (" + KEY_DEFAULT_ACTION + " in (" + Template.Action.JOIN + ")) default '" + Template.Action.SAVE.name + "', " +
          KEY_ORIGINAL_AMOUNT + " integer, " +
          KEY_ORIGINAL_CURRENCY + " text, " +
          KEY_DEBT_ID + " integer references " + TABLE_DEBTS + "(" + KEY_ROWID + ") ON DELETE SET NULL);";

  private val EVENT_CACHE_CREATE =
      "CREATE TABLE " + TABLE_EVENT_CACHE + " ( " +
          Events.TITLE + " TEXT," +
          Events.DESCRIPTION + " TEXT," +
          Events.DTSTART + " INTEGER," +
          Events.DTEND + " INTEGER," +
          Events.EVENT_TIMEZONE + " TEXT," +
          Events.DURATION + " TEXT," +
          Events.ALL_DAY + " INTEGER NOT NULL DEFAULT 0," +
          Events.RRULE + " TEXT," +
          Events.CUSTOM_APP_PACKAGE + " TEXT," +
          Events.CUSTOM_APP_URI + " TEXT);";

  private val DEBT_CREATE =
      "CREATE TABLE " + TABLE_DEBTS +
          " (" + KEY_ROWID + " integer primary key autoincrement, " +
          KEY_PAYEEID + " integer references " + TABLE_PAYEES + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_DATE + " datetime not null, " +
          KEY_LABEL + " text not null, " +
          KEY_AMOUNT + " integer, " +
          KEY_EQUIVALENT_AMOUNT + " integer,  " +
          KEY_CURRENCY + " text not null, " +
          KEY_DESCRIPTION + " text, " +
          KEY_SEALED + " boolean default 0);";

  private val CURRENCY_CREATE =
      "CREATE TABLE " + TABLE_CURRENCIES +
          " (" + KEY_ROWID + " integer primary key autoincrement, " +
          KEY_CODE + " text UNIQUE not null," +
          KEY_GROUPING + " text not null check (" + KEY_GROUPING + " in (" + Grouping.JOIN + ")) default '" + Grouping.NONE.name + "'," +
          KEY_SORT_BY + " text default 'date', " +
          KEY_SORT_DIRECTION + " text not null check (" + KEY_SORT_DIRECTION + " in ('ASC','DESC')) default 'DESC'," +
          KEY_LABEL + " text," +
          KEY_FRACTION_DIGITS + " integer," +
          KEY_SYMBOL + " text," +
          KEY_COMMODITY_TYPE + " text);";

  /**
   * in this table we store links between plan instances and transactions,
   * thus allowing us to track if an instance has been applied, and to allow editing or cancellation of
   * transactions added from plan instances
   */
  private val PLAN_INSTANCE_STATUS_CREATE =
      "CREATE TABLE " + TABLE_PLAN_INSTANCE_STATUS +
          " ( " + KEY_TEMPLATEID + " integer references " + TABLE_TEMPLATES + "(" + KEY_ROWID + ") ON DELETE CASCADE," +
          KEY_INSTANCEID + " integer," + // NO LONGER references Instances._ID in calendar content provider; instanceId is calculated from day
          KEY_TRANSACTIONID + " integer UNIQUE references " + TABLE_TRANSACTIONS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          "primary key (" + KEY_TEMPLATEID + "," + KEY_INSTANCEID + "));";

  private val CHANGES_CREATE =
      "CREATE TABLE " + TABLE_CHANGES +
          " ( " + KEY_ACCOUNTID + " integer not null references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE," +
          KEY_TYPE + " text not null check (" + KEY_TYPE + " in (" + TransactionChange.Type.JOIN + ")), " +
          KEY_SYNC_SEQUENCE_LOCAL + " integer, " +
          KEY_UUID + " text not null, " +
          KEY_TIMESTAMP + " datetime DEFAULT (strftime('%s','now')), " +
          KEY_PARENT_UUID + " text, " +
          KEY_COMMENT + " text, " +
          KEY_DATE + " datetime, " +
          KEY_VALUE_DATE + " datetime, " +
          KEY_AMOUNT + " integer, " +
          KEY_ORIGINAL_AMOUNT + " integer, " +
          KEY_ORIGINAL_CURRENCY + " text, " +
          KEY_EQUIVALENT_AMOUNT + " integer, " +
          KEY_CATID + " integer references " + TABLE_CATEGORIES + "(" + KEY_ROWID + ") ON DELETE SET NULL, " +
          KEY_PAYEEID + " integer references " + TABLE_PAYEES + "(" + KEY_ROWID + ") ON DELETE SET NULL, " +
          KEY_TRANSFER_ACCOUNT + " integer references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE SET NULL," +
          KEY_METHODID + " integer references " + TABLE_METHODS + "(" + KEY_ROWID + ") ON DELETE SET NULL," +
          KEY_CR_STATUS + " text check (" + KEY_CR_STATUS + " in (" + CrStatus.JOIN + "))," +
          KEY_STATUS + " integer default 0, " +
          KEY_REFERENCE_NUMBER + " text);";

  private val BUDGETS_CREATE =
      "CREATE TABLE " + TABLE_BUDGETS + " ( " +
          KEY_ROWID + " integer primary key autoincrement, " +
          KEY_TITLE + " text not null default '', " +
          KEY_DESCRIPTION + " text not null, " +
          KEY_GROUPING + " text not null check (" + KEY_GROUPING + " in (" + Grouping.JOIN + ")), " +
          KEY_ACCOUNTID + " integer references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_CURRENCY + " text, " +
          KEY_START + " datetime, " +
          KEY_END + " datetime, " +
          KEY_IS_DEFAULT + " boolean default 0, " +
          KEY_UUID + " text)";

  private val BUDGETS_CATEGORY_CREATE =
      "CREATE TABLE " + TABLE_BUDGET_ALLOCATIONS + " ( " +
          KEY_BUDGETID + " integer not null references " + TABLE_BUDGETS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_CATID + " integer not null references " + TABLE_CATEGORIES + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_YEAR + " integer, " +
          KEY_SECOND_GROUP + " integer, " +
          KEY_BUDGET + " integer, " +
          KEY_BUDGET_ROLLOVER_PREVIOUS + " integer, " +
          KEY_BUDGET_ROLLOVER_NEXT + " integer, " +
          KEY_ONE_TIME + " boolean default 0, " +
          "primary key (" + KEY_BUDGETID + "," + KEY_CATID + "," + KEY_YEAR + "," + KEY_SECOND_GROUP + "));";


  private val SETTINGS_CREATE =
      "CREATE TABLE " + TABLE_SETTINGS + " (" +
          KEY_KEY + " text unique not null, " +
          KEY_VALUE + " text);";

  private val TRANSACTIONS_TAGS_CREATE =
      "CREATE TABLE " + TABLE_TRANSACTIONS_TAGS +
          " ( " + KEY_TAGID + " integer references " + TABLE_TAGS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_TRANSACTIONID + " integer references " + TABLE_TRANSACTIONS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          "primary key (" + KEY_TAGID + "," + KEY_TRANSACTIONID + "));";

  private val ACCOUNT_TAGS_CREATE =
      "CREATE TABLE " + TABLE_ACCOUNTS_TAGS +
          " ( " + KEY_TAGID + " integer references " + TABLE_TAGS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_ACCOUNTID + " integer references " + TABLE_ACCOUNTS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          "primary key (" + KEY_TAGID + "," + KEY_ACCOUNTID + "));";

  private val INSERT_TRANSFER_TAGS_TRIGGER =
      String.format(Locale.ROOT, "CREATE TRIGGER insert_transfer_tags AFTER INSERT ON %1\$s " +
              "WHEN %2\$s IS NOT NULL " +
              "BEGIN INSERT INTO %1\$s (%3\$s, %4\$s) VALUES (%2\$s, new.%4\$s); END",
          TABLE_TRANSACTIONS_TAGS, SELECT_TRANSFER_PEER("new"), KEY_TRANSACTIONID, KEY_TAGID);

  private val DELETE_TRANSFER_TAGS_TRIGGER =
      String.format(Locale.ROOT, "CREATE TRIGGER delete_transfer_tags AFTER DELETE ON %1\$s " +
              "WHEN %2\$s IS NOT NULL " +
              "BEGIN DELETE FROM %1\$s WHERE %3\$s = %2\$s; END",
          TABLE_TRANSACTIONS_TAGS, SELECT_TRANSFER_PEER("old"), KEY_TRANSACTIONID);

  private fun SELECT_TRANSFER_PEER(reference: String): String {
    return String.format(Locale.ROOT, "(SELECT %1\$s FROM %2\$s WHERE %3\$s = %4\$s.%5\$s)", KEY_TRANSFER_PEER, TABLE_TRANSACTIONS, KEY_ROWID, reference, KEY_TRANSACTIONID);
  }

  private val TEMPLATES_TAGS_CREATE =
      "CREATE TABLE " + TABLE_TEMPLATES_TAGS +
          " ( " + KEY_TAGID + " integer references " + TABLE_TAGS + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          KEY_TEMPLATEID + " integer references " + TABLE_TEMPLATES + "(" + KEY_ROWID + ") ON DELETE CASCADE, " +
          "primary key (" + KEY_TAGID + "," + KEY_TEMPLATEID + "));";

  override fun onConfigure(db: SupportSQLiteDatabase) {
    super.onConfigure(db);
    if (!db.isReadOnly) {
      db.execSQL("PRAGMA legacy_alter_table=ON;");
    }
  }

  override fun onCorruption(db: SupportSQLiteDatabase) {
    throw RuntimeException("Database corrupted");
  }

  private fun createCustomFeatureTables(db: SupportSQLiteDatabase) {
    db.execSQL("""
      CREATE TABLE IF NOT EXISTS $TABLE_ACCOUNTS_METHODS (
        $KEY_ACCOUNTID INTEGER NOT NULL REFERENCES $TABLE_ACCOUNTS($KEY_ROWID) ON DELETE CASCADE,
        $KEY_METHODID INTEGER NOT NULL REFERENCES $TABLE_METHODS($KEY_ROWID) ON DELETE CASCADE,
        PRIMARY KEY ($KEY_ACCOUNTID, $KEY_METHODID)
      );
    """.trimIndent())
    db.execSQL("""
      CREATE TABLE IF NOT EXISTS $TABLE_REFUND_TRACKER (
        $KEY_ROWID INTEGER PRIMARY KEY AUTOINCREMENT,
        $KEY_DEBIT_TX_ID INTEGER NOT NULL UNIQUE REFERENCES $TABLE_TRANSACTIONS($KEY_ROWID) ON DELETE CASCADE,
        $KEY_CREDIT_TX_ID INTEGER REFERENCES $TABLE_TRANSACTIONS($KEY_ROWID) ON DELETE SET NULL,
        $KEY_PAYEEID INTEGER REFERENCES $TABLE_PAYEES($KEY_ROWID),
        $KEY_EXPECTED_AMOUNT INTEGER NOT NULL,
        $KEY_STATUS TEXT NOT NULL DEFAULT 'PENDING',
        $KEY_INITIATED_DATE INTEGER NOT NULL,
        $KEY_SETTLED_DATE INTEGER,
        $KEY_REFERENCE_NUMBER TEXT,
        $KEY_COMMENT TEXT
      );
    """.trimIndent())
    db.execSQL("""
      CREATE TABLE IF NOT EXISTS $TABLE_EVENTS (
        $KEY_ROWID INTEGER PRIMARY KEY AUTOINCREMENT,
        $KEY_LABEL TEXT NOT NULL,
        $KEY_PURPOSE TEXT,
        $KEY_START_DATE INTEGER NOT NULL,
        $KEY_END_DATE INTEGER NOT NULL,
        $KEY_STATUS TEXT NOT NULL DEFAULT 'ACTIVE',
        $KEY_BUDGET REAL DEFAULT 0.0,
        $KEY_COLOR INTEGER DEFAULT 0
      );
    """.trimIndent())
    db.execSQL("""
      CREATE TABLE IF NOT EXISTS $TABLE_TRANSACTIONS_EVENTS (
        $KEY_TRANSACTIONID INTEGER NOT NULL REFERENCES $TABLE_TRANSACTIONS($KEY_ROWID) ON DELETE CASCADE,
        $KEY_EVENT_ID INTEGER NOT NULL REFERENCES $TABLE_EVENTS($KEY_ROWID) ON DELETE CASCADE,
        PRIMARY KEY ($KEY_TRANSACTIONID, $KEY_EVENT_ID)
      );
    """.trimIndent())
    org.totschnig.myexpenses.db2.CommitmentMigrationHelper.ensureTablesAndMigrate(db)
  }

  override fun onOpen(db: SupportSQLiteDatabase) {
    super.onOpen(db);
    //since API 16 we could use onConfigure to enable foreign keys
    //which is run before onUpgrade
    //but this makes upgrades more difficult, since then you have to maintain the constraint in
    //each step of a multi statement upgrade with table rename
    //we stick to doing upgrades with foreign keys disabled which forces us
    //to take care of ensuring consistency during upgrades
    if (!db.isReadOnly) {
      db.execSQL("PRAGMA foreign_keys=ON;");
      db.execSQL("PRAGMA recursive_triggers = ON;");
      createCustomFeatureTables(db);
      createOrRefreshViews(db);
      db.checkDefaultTransferCategory();
      db.cleanupDuplicatePaymentMethods();
      if (!prefHandler.getBoolean(PrefKey.SEEDED_DEFAULT_PAYMENT_METHODS, false)) {
        db.ensurePreDefinedPaymentMethods();
        prefHandler.putBoolean(PrefKey.SEEDED_DEFAULT_PAYMENT_METHODS, true);
      }
      runCatching {
        db.execSQL("ALTER TABLE $TABLE_SUBSCRIPTIONS ADD COLUMN cancel_before_renewal INTEGER DEFAULT 0;")
      }
      db.cleanupPayeePrefixesAndDuplicates()
      db.healLegacyAttachmentUris()
      org.totschnig.myexpenses.util.AttachmentHealHelper.healAllMissingPicturesAsync(context)
      if (!prefHandler.getBoolean(PrefKey.SEEDED_DEFAULT_INCOME_CATEGORIES, false)) {
        runCatching {
          setupIncomeCategories(db, context.resources)
          db.execSQL("UPDATE $TABLE_CATEGORIES SET $KEY_LABEL = 'Bank Interest', $KEY_LABEL_NORMALIZED = 'bank interest' WHERE $KEY_LABEL = 'Interest' AND $KEY_UUID = '6e75f783-9732-4838-921f-4531b3ae1ba0'")
          prefHandler.putBoolean(PrefKey.SEEDED_DEFAULT_INCOME_CATEGORIES, true)
        }.onFailure {
          Timber.e(it, "Failed to seed default income categories")
        }
      }
    }
  }

  private fun SupportSQLiteDatabase.cleanupPayeePrefixesAndDuplicates() {
    runCatching {
      // 1. Find payees starting with Sender: or To: or To, or containing newlines
      query("SELECT _id, name, iban FROM $TABLE_PAYEES WHERE name LIKE 'Sender:%' OR name LIKE 'To %' OR name LIKE 'To:%' OR instr(name, char(10)) > 0 OR instr(name, char(13)) > 0").use { cursor ->
        val toClean = mutableListOf<Triple<Long, String, String?>>()
        while (cursor.moveToNext()) {
          val id = cursor.getLong(0)
          val name = cursor.getString(1)
          val iban = if (cursor.isNull(2)) null else cursor.getString(2)
          toClean.add(Triple(id, name, iban))
        }
        for ((dirtyId, dirtyName, iban) in toClean) {
          val clean = org.totschnig.myexpenses.util.upi.UpiReceiptParser.cleanPayee(dirtyName)
          if (clean.isBlank()) continue

          // Check if a canonical payee with clean name already exists (or space-normalized)
          var canonicalId: Long? = null
          query(SimpleSQLiteQuery("SELECT _id FROM $TABLE_PAYEES WHERE name = ? COLLATE NOCASE AND _id != ?", arrayOf<Any>(clean, dirtyId))).use { c ->
            if (c.moveToFirst()) canonicalId = c.getLong(0)
          }
          if (canonicalId == null) {
            val noSpaces = clean.replace(" ", "")
            query(SimpleSQLiteQuery("SELECT _id FROM $TABLE_PAYEES WHERE REPLACE(name, ' ', '') = ? COLLATE NOCASE AND _id != ?", arrayOf<Any>(noSpaces, dirtyId))).use { c ->
              if (c.moveToFirst()) canonicalId = c.getLong(0)
            }
          }

          if (canonicalId != null) {
            // Re-link transactions, templates, debts, and branches from dirtyId to canonicalId
            execSQL("UPDATE $TABLE_TRANSACTIONS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dirtyId))
            execSQL("UPDATE $TABLE_TEMPLATES SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dirtyId))
            execSQL("UPDATE $TABLE_DEBTS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dirtyId))
            execSQL("UPDATE $TABLE_PAYEES SET $KEY_PARENTID = ? WHERE $KEY_PARENTID = ?", arrayOf<Any>(canonicalId, dirtyId))
            // If canonical payee has no iban, copy iban from dirtyId
            if (iban != null) {
              execSQL("UPDATE $TABLE_PAYEES SET $KEY_IBAN = ? WHERE _id = ? AND ($KEY_IBAN IS NULL OR $KEY_IBAN = '')", arrayOf<Any>(iban, canonicalId))
            }
            // Delete dirty duplicate payee
            execSQL("DELETE FROM $TABLE_PAYEES WHERE _id = ?", arrayOf<Any>(dirtyId))
          } else {
            // No canonical duplicate exists yet, simply rename the dirty payee to its clean name!
            execSQL("UPDATE $TABLE_PAYEES SET name = ? WHERE _id = ?", arrayOf<Any>(clean, dirtyId))
          }
        }
      }

      // 2. Merge case-insensitive duplicate payees
      query("SELECT _id, name, iban FROM $TABLE_PAYEES WHERE $KEY_PARENTID IS NULL ORDER BY _id ASC").use { cursor ->
        val seen = mutableMapOf<String, Long>()
        val duplicates = mutableListOf<Pair<Long, Long>>() // dirtyId to canonicalId
        while (cursor.moveToNext()) {
          val id = cursor.getLong(0)
          val name = cursor.getString(1).trim()
          val key = name.lowercase(java.util.Locale.ROOT)
          val canonical = seen[key]
          if (canonical != null) {
            duplicates.add(Pair(id, canonical))
          } else {
            seen[key] = id
          }
        }
        for ((dupId, canonicalId) in duplicates) {
          execSQL("UPDATE $TABLE_TRANSACTIONS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dupId))
          execSQL("UPDATE $TABLE_TEMPLATES SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dupId))
          execSQL("UPDATE $TABLE_DEBTS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dupId))
          execSQL("UPDATE $TABLE_PAYEES SET $KEY_PARENTID = ? WHERE $KEY_PARENTID = ?", arrayOf<Any>(canonicalId, dupId))
          query(SimpleSQLiteQuery("SELECT iban FROM $TABLE_PAYEES WHERE _id = ?", arrayOf<Any>(dupId))).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) {
              val dupIban = c.getString(0)
              execSQL("UPDATE $TABLE_PAYEES SET $KEY_IBAN = ? WHERE _id = ? AND ($KEY_IBAN IS NULL OR $KEY_IBAN = '')", arrayOf<Any>(dupIban, canonicalId))
            }
          }
          execSQL("DELETE FROM $TABLE_PAYEES WHERE _id = ?", arrayOf<Any>(dupId))
        }
      }

      // 3. Clean corporate suffixes and merge into canonical root payees (e.g. ZEPTO MARKETPLACE PRIVATE LIMITED -> Zepto)
      val rootPayees = mutableListOf<Triple<Long, String, String?>>()
      query("SELECT _id, name, iban FROM $TABLE_PAYEES WHERE $KEY_PARENTID IS NULL ORDER BY _id ASC").use { cursor ->
        while (cursor.moveToNext()) {
          val id = cursor.getLong(0)
          val name = cursor.getString(1)
          val iban = if (cursor.isNull(2)) null else cursor.getString(2)
          rootPayees.add(Triple(id, name, iban))
        }
      }
      val corporateSuffixRegex = Regex(
            """(?i)\s+(?:marketplace\s+private\s+limited|marketplace\s+pvt\s+ltd|marketplace|private\s+limited|pvt\s+ltd|pvt\.?\s*ltd\.?|india\s+private\s+limited|india\s+pvt\s+ltd|retail\s+limited|retail\s+private\s+limited|services\s+private\s+limited|technologies\s+private\s+limited|solutions\s+private\s+limited|payments\s+private\s+limited|enterprises|llp|ltd\.?|limited)\s*$"""
        )
        for ((dirtyId, dirtyName, iban) in rootPayees) {
          var clean = org.totschnig.myexpenses.util.upi.UpiReceiptParser.cleanPayee(dirtyName)
          val stripped = clean.replace(corporateSuffixRegex, "").trim()
          if (stripped.length >= 2) {
            clean = stripped
          }
          if (clean.isBlank() || clean.equals(dirtyName, ignoreCase = false)) continue

          var canonicalId: Long? = null
          query(SimpleSQLiteQuery("SELECT _id FROM $TABLE_PAYEES WHERE name = ? COLLATE NOCASE AND _id != ? AND $KEY_PARENTID IS NULL", arrayOf<Any>(clean, dirtyId))).use { c ->
            if (c.moveToFirst()) canonicalId = c.getLong(0)
          }
          if (canonicalId == null) {
            val noSpaces = clean.replace(" ", "")
            query(SimpleSQLiteQuery("SELECT _id FROM $TABLE_PAYEES WHERE REPLACE(name, ' ', '') = ? COLLATE NOCASE AND _id != ? AND $KEY_PARENTID IS NULL", arrayOf<Any>(noSpaces, dirtyId))).use { c ->
              if (c.moveToFirst()) canonicalId = c.getLong(0)
            }
          }

          if (canonicalId != null && canonicalId != dirtyId) {
            execSQL("UPDATE $TABLE_TRANSACTIONS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dirtyId))
            execSQL("UPDATE $TABLE_TEMPLATES SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dirtyId))
            execSQL("UPDATE $TABLE_DEBTS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dirtyId))
            execSQL("UPDATE $TABLE_PAYEES SET $KEY_PARENTID = ? WHERE $KEY_PARENTID = ?", arrayOf<Any>(canonicalId, dirtyId))
            if (iban != null) {
              execSQL("UPDATE $TABLE_PAYEES SET $KEY_IBAN = ? WHERE _id = ? AND ($KEY_IBAN IS NULL OR $KEY_IBAN = '')", arrayOf<Any>(iban, canonicalId))
            }
            execSQL("DELETE FROM $TABLE_PAYEES WHERE _id = ?", arrayOf<Any>(dirtyId))
          } else {
            // Rename to clean canonical name
            execSQL("UPDATE $TABLE_PAYEES SET name = ? WHERE _id = ?", arrayOf<Any>(clean, dirtyId))
          }
        }

      // 4. Deduplicate redundant child branches under the same parent
      query("SELECT _id, parent_id, iban FROM $TABLE_PAYEES WHERE $KEY_PARENTID IS NOT NULL ORDER BY _id ASC").use { cursor ->
        val seenBranches = mutableMapOf<Pair<Long, String>, Long>() // (parentId, iban) -> canonical branch ID
        val duplicateBranches = mutableListOf<Pair<Long, Long>>() // dupBranchId to canonicalBranchId
        while (cursor.moveToNext()) {
          val branchId = cursor.getLong(0)
          val parentId = cursor.getLong(1)
          val iban = if (cursor.isNull(2)) "" else cursor.getString(2).trim().lowercase(java.util.Locale.ROOT)
          val key = Pair(parentId, iban)
          val canonical = seenBranches[key]
          if (canonical != null) {
            duplicateBranches.add(Pair(branchId, canonical))
          } else {
            seenBranches[key] = branchId
          }
        }
        for ((dupId, canonicalId) in duplicateBranches) {
          execSQL("UPDATE $TABLE_TRANSACTIONS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dupId))
          execSQL("UPDATE $TABLE_TEMPLATES SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dupId))
          execSQL("UPDATE $TABLE_DEBTS SET $KEY_PAYEEID = ? WHERE $KEY_PAYEEID = ?", arrayOf<Any>(canonicalId, dupId))
          execSQL("DELETE FROM $TABLE_PAYEES WHERE _id = ?", arrayOf<Any>(dupId))
        }
      }
    }
  }

  private fun SupportSQLiteDatabase.healLegacyAttachmentUris() {
    runCatching {
      val currentAuthority = org.totschnig.myexpenses.util.AppDirHelper.getFileProviderAuthority(context)
      val legacyAuthorities = listOf(
        "org.totschnig.myexpenses.fileprovider",
        "org.totschnig.myexpenses.debug.fileprovider",
        "com.myexpenses.fileprovider",
        "com.myexpenses.debug.fileprovider"
      ).filter { it != currentAuthority }

      for (legacy in legacyAuthorities) {
        val legacyPrefix = "content://$legacy/"
        val currentPrefix = "content://$currentAuthority/"
        query(
          SimpleSQLiteQuery(
            "SELECT $KEY_ROWID, $KEY_URI FROM $TABLE_ATTACHMENTS WHERE $KEY_URI LIKE ?",
            arrayOf<Any>("$legacyPrefix%")
          )
        ).use { cursor ->
          val toUpdate = mutableListOf<Pair<Long, String>>()
          while (cursor.moveToNext()) {
            val rowId = cursor.getLong(0)
            val oldUri = cursor.getString(1)
            val newUri = oldUri.replaceFirst(legacyPrefix, currentPrefix)
            toUpdate.add(rowId to newUri)
          }
          for ((rowId, newUri) in toUpdate) {
            var existingId: Long? = null
            query(
              SimpleSQLiteQuery(
                "SELECT $KEY_ROWID FROM $TABLE_ATTACHMENTS WHERE $KEY_URI = ?",
                arrayOf<Any>(newUri)
              )
            ).use { c ->
              if (c.moveToFirst()) existingId = c.getLong(0)
            }
            if (existingId != null) {
              execSQL(
                "UPDATE OR IGNORE $TABLE_TRANSACTION_ATTACHMENTS SET $KEY_ATTACHMENT_ID = ? WHERE $KEY_ATTACHMENT_ID = ?",
                arrayOf<Any>(existingId, rowId)
              )
              execSQL("DELETE FROM $TABLE_ATTACHMENTS WHERE $KEY_ROWID = ?", arrayOf<Any>(rowId))
            } else {
              execSQL("UPDATE $TABLE_ATTACHMENTS SET $KEY_URI = ? WHERE $KEY_ROWID = ?", arrayOf<Any>(newUri, rowId))
            }
          }
        }
        runCatching {
          execSQL(
            "UPDATE $TABLE_COMMITMENT_ATTACHMENTS SET $KEY_URI = ? || substr($KEY_URI, ?) WHERE $KEY_URI LIKE ?",
            arrayOf<Any>(currentPrefix, legacyPrefix.length + 1, "$legacyPrefix%")
          )
        }
      }
    }.onFailure {
      Timber.e(it, "Failed to heal legacy attachment URIs")
    }
  }

  override fun onCreate(db: SupportSQLiteDatabase) {
    db.execSQL(DATABASE_CREATE);
    db.execSQL(SPLIT_PART_CR_STATUS_TRIGGER_CREATE);
    db.execSQL(EQUIVALENT_AMOUNTS_CREATE);
    db.execSQL(ATTACHMENTS_CREATE);
    db.execSQL(TRANSACTIONS_ATTACHMENTS_CREATE);
    db.execSQL(TRANSACTIONS_UUID_INDEX_CREATE);
    db.execSQL(PAYEE_CREATE);
    db.execSQL(PAYEE_UNIQUE_INDEX);
    db.execSQL(PAYMENT_METHODS_CREATE);
    db.execSQL(TEMPLATE_CREATE);
    db.execSQL(PLAN_INSTANCE_STATUS_CREATE);
    db.execSQL(CATEGORIES_CREATE);
    db.execSQL(CATEGORY_UUID_INDEX_CREATE);
    db.createOrRefreshCategoryMainCategoryUniqueLabel();
    db.execSQL(ACCOUNTS_CREATE);
    db.execSQL(ACCOUNTS_UUID_INDEX_CREATE);
    db.execSQL(SYNC_STATE_CREATE);
    db.execSQL(ACCOUNT_TYPE_CREATE);
    db.execSQL(ACCOUNT_FLAG_CREATE);
    db.execSQL(ACCOUNTTYE_METHOD_CREATE);
    val accountTypes = db.insertDefaultAccountTypesAndMethods();
    db.insertDefaultAccountFlags();
    db.execSQL(DEFAULT_FLAG_TRIGGER);
    db.execSQL(CURRENCY_CREATE);
    //category for splits needed to honour foreign constraint
    val initialValues = ContentValues()
    initialValues.put(KEY_ROWID, SPLIT_CATID);
    initialValues.put(KEY_PARENTID, SPLIT_CATID);
    initialValues.put(KEY_LABEL, "__SPLIT_TRANSACTION__");
    db.insert(TABLE_CATEGORIES, CONFLICT_NONE, initialValues);
    insertDefaultTransferCategory(db, context.getString(R.string.transfer));
    insertCurrencies(db);
    db.execSQL(EVENT_CACHE_CREATE);
    db.execSQL(CHANGES_CREATE);
    db.execSQL(BANK_CREATE);
    db.execSQL(ATTRIBUTES_CREATE);
    insertFinTSAttributes(db);
    db.execSQL(TRANSACTION_ATTRIBUTES_CREATE);
    db.execSQL(ACCOUNT_ATTRIBUTES_CREATE);

    //Index
    db.execSQL(TRANSACTIONS_CAT_ID_INDEX);
    db.execSQL("CREATE INDEX templates_cat_id_index on " + TABLE_TEMPLATES + "(" + KEY_CATID + ")");
    db.execSQL(TRANSACTIONS_PAYEE_ID_INDEX);
    db.execSQL("CREATE INDEX templates_payee_id_index on " + TABLE_TEMPLATES + "(" + KEY_PAYEEID + ")");
    db.execSQL(TRANSACTIONS_PARENT_ID_INDEX);

    db.execSQL(TAGS_CREATE);
    db.execSQL(TRANSACTIONS_TAGS_CREATE);
    db.execSQL(ACCOUNT_TAGS_CREATE);
    createOrRefreshTransferTagsTriggers(db);
    db.execSQL(TEMPLATES_TAGS_CREATE);

    // Triggers
    createOrRefreshTransactionTriggers(db);
    db.createOrRefreshTransactionLinkedTableTriggers();
    db.createOrRefreshTransactionUsageTriggers();
    db.createOrRefreshAccountTriggers();
    db.createCategoryTypeTriggers();
    db.createOrRefreshEquivalentAmountTriggers();
    db.execSQL(TRANSFER_PEER_TRIGGER);

    db.execSQL(SETTINGS_CREATE);
    //TODO evaluate if we should get rid of the split transaction category id
    db.execSQL("CREATE TRIGGER protect_split_transaction" +
        "   BEFORE DELETE" +
        "   ON " + TABLE_CATEGORIES +
        "   WHEN (OLD." + KEY_ROWID + " = " + SPLIT_CATID + ")" +
        "   BEGIN" +
        "   SELECT RAISE (FAIL, 'split category can not be deleted'); " +
        "   END;");
    db.execSQL(ACCOUNT_EXCHANGE_RATES_CREATE);
    db.createOrRefreshAccountMetadataTrigger();
    db.execSQL(BUDGETS_CREATE);
    db.execSQL(BUDGETS_CATEGORY_CREATE);
    db.execSQL("CREATE INDEX budget_allocations_cat_id_index on " + TABLE_BUDGET_ALLOCATIONS + "(" + KEY_CATID + ")");

    db.execSQL(DEBT_CREATE);
    db.createOrRefreshTransactionDebtTriggers();

    db.execSQL(ACCOUNT_REMAP_TRANSFER_TRIGGER_CREATE);

    db.createOrRefreshCategoryHierarchyTrigger();
    db.createArchiveTriggers();

    db.execSQL(PARTY_HIERARCHY_TRIGGER);

    createCustomFeatureTables(db);
    createOrRefreshViews(db);
    //insertTestData(db, accountTypes,1, 500);

    db.insertNullRows();

    db.execSQL(PRICES_CREATE);
    db.execSQL(PRIORITIZED_PRICES_CREATE);

    db.execSQL(LOANS_CREATE);
    db.execSQL(EMI_INSTALLMENTS_CREATE);
    db.execSQL(EMI_INSTALLMENTS_LOAN_ID_INDEX);
    db.execSQL(CREDIT_CARD_DETAILS_CREATE);
    db.execSQL(INSURANCE_POLICIES_CREATE);
    db.execSQL(SUBSCRIPTIONS_CREATE);
    db.execSQL(COMMITMENT_PAYMENTS_CREATE);
    db.execSQL(COMMITMENT_PAYMENTS_IDX);
    db.execSQL(UTILITY_METERS_CREATE);
    db.execSQL(UTILITY_METERS_IDX);
    db.execSQL(COMMITMENT_ATTACHMENTS_CREATE);
    db.execSQL(COMMITMENT_ATTACHMENTS_IDX);

    super.onCreate(db);
  }

  fun createOrRefreshTransferTagsTriggers(db: SupportSQLiteDatabase) {
    db.execSQL("DROP TRIGGER IF EXISTS insert_transfer_tags");
    db.execSQL("DROP TRIGGER IF EXISTS delete_transfer_tags");
    db.execSQL(INSERT_TRANSFER_TAGS_TRIGGER);
    db.execSQL(DELETE_TRANSFER_TAGS_TRIGGER);
  }

/*  private void insertTestData(SupportSQLiteDatabase db, Map<String, Long> accountTypes, int countGroup, int countChild) {
    var categories = MoreDbUtilsKt.setupDefaultCategories(db, MyApplication.instance.getResources()).getFirst();
    for (var i = 1; i <= countGroup; i++) {
      LocalDateTime date = LocalDateTime.now().plusMonths(25);
      AccountInfo testAccount = new AccountInfo("Test account " + i, accountTypes.get(AccountType.Companion.getBANK().getName()), 0);
      var testAccountId = db.insert(TABLE_ACCOUNTS, CONFLICT_NONE, testAccount.getContentValues());
      for (var j = 1; j <= countChild; j++) {
        var catId = j % (categories -1) + 1 ; //prevent assignment of split cat_id
        var payeeId = db.insert(TABLE_PAYEES, CONFLICT_NONE, new PayeeInfo("Payee " + i + "_" + j).getContentValues());
        date = date.minusDays(3);
        TransactionInfo transactionInfo = new TransactionInfo(testAccountId, 0, date, "Transaction " + j, payeeId, null, catId, null, null, CrStatus.UNRECONCILED);
        db.insert(
            TABLE_TRANSACTIONS,
            CONFLICT_NONE,
            transactionInfo.getContentValues()
        );
      }
    }
  }*/

  private fun insertCurrencies(db: SupportSQLiteDatabase) {
    val initialValues = ContentValues()
    for (currency in CurrencyEnum.values()) {
      initialValues.clear();
      initialValues.put(KEY_CODE, currency.name);
      val code = currency.name;
      if (CurrencyEnum.isPreciousMetal(code)) {
        initialValues.put(KEY_COMMODITY_TYPE, CommodityType.COMMODITY.name);
      }
      db.insert(TABLE_CURRENCIES, CONFLICT_NONE, initialValues);
    }
  }

  /*
   * in onUpgrade, we can not rely on the constants, since we need the statements to be executed as defined
   * as is
   * if we would use the constants, and they change in the future, we would no longer have the same upgrade
   * and this can lead to bugs, if a later upgrade relies on column names as defined earlier,
   * and a user upgrading several versions at once would get a broken upgrade process
   */
  override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
    try {
      Timber.i("Upgrading database from version %d to %d", oldVersion, newVersion);
      if (oldVersion < 17) {
        db.execSQL("drop table accounts");
        db.execSQL("CREATE TABLE accounts (_id integer primary key autoincrement, label text not null, " +
            "opening_balance integer, description text, currency text not null);");
        //db.execSQL("ALTER TABLE expenses add column account_id integer");
      }

      if (oldVersion < 18) {
        db.execSQL("CREATE TABLE payee (_id integer primary key autoincrement, name text unique not null);");
        db.execSQL("ALTER TABLE expenses add column payee text");
      }

      if (oldVersion < 19) {
        db.execSQL("ALTER TABLE expenses add column transfer_peer text");
      }

      if (oldVersion < 20) {
        db.execSQL("CREATE TABLE transactions ( _id integer primary key autoincrement, comment text not null, " +
            "date datetime not null, amount integer not null, cat_id integer, account_id integer, " +
            "payee  text, transfer_peer integer default null);");
        db.execSQL("INSERT INTO transactions (comment,date,amount,cat_id,account_id,payee,transfer_peer)" +
            " SELECT comment,date,CAST(ROUND(amount*100) AS INTEGER),cat_id,account_id,payee,transfer_peer FROM expenses");
        db.execSQL("DROP TABLE expenses");
        db.execSQL("ALTER TABLE accounts RENAME to accounts_old");
        db.execSQL("CREATE TABLE accounts (_id integer primary key autoincrement, label text not null, " +
            "opening_balance integer, description text, currency text not null);");
        db.execSQL("INSERT INTO accounts (label,opening_balance,description,currency)" +
            " SELECT label,CAST(ROUND(opening_balance*100) AS INTEGER),description,currency FROM accounts_old");
        db.execSQL("DROP TABLE accounts_old");
      }

      if (oldVersion < 21) {
        db.execSQL("CREATE TABLE paymentmethods (_id integer primary key autoincrement, label text not null, type integer default 0);");
        db.execSQL("CREATE TABLE accounttype_paymentmethod (type text, method_id integer, primary key (type,method_id));");
        var initialValues: ContentValues
        var _id: Long = 0
        for (pm in PreDefinedPaymentMethod.values()) {
          initialValues = ContentValues()
          initialValues.put("label", pm.name);
          initialValues.put("type", pm.paymentType);
          _id = db.insert("paymentmethods", CONFLICT_NONE, initialValues);
          initialValues = ContentValues()
          initialValues.put("method_id", _id);
          initialValues.put("type", "BANK");
          db.insert("accounttype_paymentmethod", CONFLICT_NONE, initialValues);
        }
        db.execSQL("ALTER TABLE transactions add column payment_method_id integer");
        db.execSQL("ALTER TABLE accounts add column type text default 'CASH'");
      }

      if (oldVersion < 22) {
        db.execSQL("CREATE TABLE templates ( _id integer primary key autoincrement, comment text not null, " +
            "amount integer not null, cat_id integer, account_id integer, payee text, transfer_peer integer default null, " +
            "payment_method_id integer, title text not null);");
      }

      if (oldVersion < 23) {
        db.execSQL("ALTER TABLE templates RENAME to templates_old");
        db.execSQL("CREATE TABLE templates ( _id integer primary key autoincrement, comment text not null, " +
            "amount integer not null, cat_id integer, account_id integer, payee text, transfer_peer integer default null, " +
            "payment_method_id integer, title text not null, unique(account_id, title));");
        try {
          db.execSQL("INSERT INTO templates(comment,amount,cat_id,account_id,payee,transfer_peer,payment_method_id,title)" +
              " SELECT comment,amount,cat_id,account_id,payee,transfer_peer,payment_method_id,title FROM templates_old");
        } catch (e: SQLiteConstraintException) {
          Timber.w(e);
          //theoretically we could have entered duplicate titles for one account
          //we silently give up in that case (since this concerns only a narrowly distributed alpha version)
        }
        db.execSQL("DROP TABLE templates_old");
      }

      if (oldVersion < 24) {
        db.execSQL("ALTER TABLE templates add column usages integer default 0");
      }

      if (oldVersion < 25) {
        //for transactions that were not transfers, transfer_peer was set to null in transactions, but to 0 in templates
        db.execSQL("update transactions set transfer_peer=0 WHERE transfer_peer is null;");
      }

      if (oldVersion < 26) {
        db.execSQL("alter table accounts add column color integer default -6697984");
      }

      if (oldVersion < 27) {
        db.execSQL("CREATE TABLE feature_used (feature text not null);");
      }

      if (oldVersion < 28) {
        db.execSQL("ALTER TABLE transactions RENAME to transactions_old");
        db.execSQL("CREATE TABLE transactions(_id integer primary key autoincrement, comment text, date datetime not null, amount integer not null, " +
            "cat_id integer references categories(_id), account_id integer not null references accounts(_id),payee text, " +
            "transfer_peer integer references transactions(_id), transfer_account integer references accounts(_id), " +
            "method_id integer references paymentmethods(_id));");
        db.execSQL("INSERT INTO transactions (_id,comment,date,amount,cat_id,account_id,payee,transfer_peer,transfer_account,method_id) " +
            "SELECT _id,comment,date,amount, " +
            "CASE WHEN transfer_peer THEN null ELSE CASE WHEN cat_id THEN cat_id ELSE null END END, " +
            "account_id,payee, " +
            "CASE WHEN transfer_peer THEN transfer_peer ELSE null END, " +
            "CASE WHEN transfer_peer THEN cat_id ELSE null END, " +
            "CASE WHEN payment_method_id THEN payment_method_id ELSE null END " +
            "FROM transactions_old");
        db.execSQL("ALTER TABLE accounts RENAME to accounts_old");
        db.execSQL("CREATE TABLE accounts (_id integer primary key autoincrement, label text not null, opening_balance integer, description text, " +
            "currency text not null, type text not null check (type in ('CASH','BANK','CCARD','ASSET','LIABILITY')) default 'CASH', color integer default -3355444);");
        db.execSQL("INSERT INTO accounts (_id,label,opening_balance,description,currency,type,color) " +
            "SELECT _id,label,opening_balance,description,currency,type,color FROM accounts_old");
        //previously templates where not deleted if referred to accounts were deleted
        db.execSQL("DELETE FROM templates where account_id not in (SELECT _id FROM accounts) or (cat_id != 0 and transfer_peer = 1 and cat_id not in (SELECT _id from accounts))");
        db.execSQL("ALTER TABLE templates RENAME to templates_old");
        db.execSQL("CREATE TABLE templates ( _id integer primary key autoincrement, comment text not null, amount integer not null, " +
            "cat_id integer references categories(_id), account_id integer not null references accounts(_id),payee text, " +
            "transfer_peer boolean default 0, transfer_account integer references accounts(_id),method_id integer references paymentmethods(_id), " +
            "title text not null, usages integer default 0, unique(account_id,title));");
        db.execSQL("INSERT INTO templates (_id,comment,amount,cat_id,account_id,payee,transfer_peer,transfer_account,method_id,title,usages) " +
            "SELECT _id,comment,amount," +
            "CASE WHEN transfer_peer THEN null ELSE CASE WHEN cat_id THEN cat_id ELSE null END END, " +
            "account_id,payee, " +
            "CASE WHEN transfer_peer THEN 1 ELSE 0 END, " +
            "CASE WHEN transfer_peer THEN cat_id ELSE null END, " +
            "CASE WHEN payment_method_id THEN payment_method_id ELSE null END, " +
            "title,usages FROM templates_old");
        db.execSQL("ALTER TABLE categories RENAME to categories_old");
        db.execSQL("CREATE TABLE categories (_id integer primary key autoincrement, label text not null, parent_id integer references categories(_id), " +
            "usages integer default 0, unique (label,parent_id));");
        db.execSQL("INSERT INTO categories (_id,label,parent_id,usages) " +
            "SELECT _id,label,CASE WHEN parent_id THEN parent_id ELSE null END,usages FROM categories_old");
        db.execSQL("ALTER TABLE paymentmethods RENAME to paymentmethods_old");
        db.execSQL("CREATE TABLE paymentmethods (_id integer primary key autoincrement, label text not null, type integer check (type in (-1,0,1)) default 0);");
        db.execSQL("INSERT INTO paymentmethods (_id,label,type) SELECT _id,label,type FROM paymentmethods_old");
        db.execSQL("ALTER TABLE accounttype_paymentmethod RENAME to accounttype_paymentmethod_old");
        db.execSQL("CREATE TABLE accounttype_paymentmethod (type text not null check (type in ('CASH','BANK','CCARD','ASSET','LIABILITY')), method_id integer references paymentmethods (_id), primary key (type,method_id));");
        db.execSQL("INSERT INTO accounttype_paymentmethod (type,method_id) SELECT type,method_id FROM accounttype_paymentmethod_old");
        db.execSQL("DROP TABLE transactions_old");
        db.execSQL("DROP TABLE accounts_old");
        db.execSQL("DROP TABLE templates_old");
        db.execSQL("DROP TABLE categories_old");
        db.execSQL("DROP TABLE paymentmethods_old");
        db.execSQL("DROP TABLE accounttype_paymentmethod_old");
        //Changes to handle
        //1) Transfer account no longer stored as cat_id but in transfer_account (in transactions and templates)
        //2) parent_id for categories uses foreign key on itself, hence root categories have null instead of 0 as parent_id
        //3) catId etc now need to be null instead of 0
        //4) transactions payment_method_id renamed to method_id
      }

      if (oldVersion < 29) {
        db.execSQL("ALTER TABLE transactions add column status integer default 0");
      }

      if (oldVersion < 30) {
        db.execSQL("ALTER TABLE transactions add column parent_id integer references transactions (_id)");
        //      db.execSQL("CREATE VIEW committed AS SELECT * FROM transactions WHERE status != 2;");
        //      db.execSQL("CREATE VIEW uncommitted AS SELECT * FROM transactions WHERE status = 2;");
        val initialValues = ContentValues()
        initialValues.put("_id", 0);
        initialValues.put("parent_id", 0);
        initialValues.put("label", "__SPLIT_TRANSACTION__");
        db.insert("categories", CONFLICT_NONE, initialValues);
      }

      if (oldVersion < 31) {
        //in an alpha version distributed on Google Play, we had SPLIT_CATID as -1
        val initialValues = ContentValues()
        initialValues.put("_id", 0);
        initialValues.put("parent_id", 0);
        db.update("categories", CONFLICT_NONE, initialValues, "_id=-1", null);
      }

      if (oldVersion < 32) {
        db.execSQL("ALTER TABLE accounts add column grouping text not null check (grouping in " +
            "('NONE','DAY','WEEK','MONTH','YEAR')) default 'NONE'");
      }

      if (oldVersion < 33) {
        db.execSQL("ALTER TABLE accounts add column usages integer default 0");
        db.execSQL("UPDATE accounts SET usages = (SELECT count(*) FROM transactions WHERE account_id = accounts._id AND parent_id IS null)");
      }

      if (oldVersion < 34) {
        //fix for https://github.com/mtotschnig/MyExpenses/issues/69
        db.execSQL("UPDATE transactions set date = (SELECT date from transactions parent WHERE parent._id = transactions.parent_id) WHERE parent_id IS NOT null");
      }

      if (oldVersion < 35) {
        db.execSQL("ALTER TABLE transactions add column cr_status text not null check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED')) default 'UNRECONCILED'");
      }

      if (oldVersion < 36) {
        //move payee field in transactions from text to foreign key
        db.execSQL("ALTER TABLE transactions RENAME to transactions_old");
        db.execSQL("CREATE TABLE transactions (" +
            " _id integer primary key autoincrement," +
            " comment text, date datetime not null," +
            " amount integer not null," +
            " cat_id integer references categories(_id)," +
            " account_id integer not null references accounts(_id)," +
            " payee_id integer references payee(_id)," +
            " transfer_peer integer references transactions(_id)," +
            " transfer_account integer references accounts(_id)," +
            " method_id integer references paymentmethods(_id)," +
            " parent_id integer references transactions(_id)," +
            " status integer default 0," +
            " cr_status text not null check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED')) default 'RECONCILED')");
        //insert all payees that are stored in transactions, but are not in payee
        db.execSQL("INSERT INTO payee (name) SELECT DISTINCT payee FROM transactions_old WHERE payee != '' AND NOT exists (SELECT 1 FROM payee WHERE name=transactions_old.payee)");
        db.execSQL("INSERT INTO transactions " +
            "(_id,comment,date,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,parent_id,status,cr_status) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "date, " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "(SELECT _id from payee WHERE name = payee), " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "parent_id," +
            "status," +
            "cr_status " +
            "FROM transactions_old");
        db.execSQL("DROP TABLE transactions_old");

        //move payee field in templates from text to foreign key
        db.execSQL("ALTER TABLE templates RENAME to templates_old");
        db.execSQL("CREATE TABLE templates (" +
            " _id integer primary key autoincrement," +
            " comment text," +
            " amount integer not null," +
            " cat_id integer references categories(_id)," +
            " account_id integer not null references accounts(_id)," +
            " payee_id integer references payee(_id)," +
            " transfer_peer boolean default 0," +
            " transfer_account integer references accounts(_id)," +
            " method_id integer references paymentmethods(_id)," +
            " title text not null," +
            " usages integer default 0," +
            " unique(account_id,title));");
        //insert all payees that are stored in templates, but are not in payee
        db.execSQL("INSERT INTO payee (name) SELECT DISTINCT payee FROM templates_old WHERE payee != '' AND NOT exists (SELECT 1 FROM payee WHERE name=templates_old.payee)");
        db.execSQL("INSERT INTO templates " +
            "(_id,comment,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,title,usages) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "(SELECT _id from payee WHERE name = payee), " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "title," +
            "usages " +
            "FROM templates_old");
        db.execSQL("DROP TABLE templates_old");

        db.execSQL("DROP VIEW IF EXISTS committed");
        db.execSQL("DROP VIEW IF EXISTS uncommitted");
        //for the definition of the view, it is safe to rely on the constants,
        //since we will not alter the view, but drop it, and recreate it, if needed
        //      val viewTransactions = VIEW_DEFINITION(TABLE_TRANSACTIONS);
        //      db.execSQL("CREATE VIEW transactions_committed "  + viewTransactions + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED + ";");
        //      db.execSQL("CREATE VIEW transactions_uncommitted" + viewTransactions + " WHERE " + KEY_STATUS +  " = " + STATUS_UNCOMMITTED + ";");
        //      db.execSQL("CREATE VIEW transactions_all" + viewTransactions);
        //      db.execSQL("CREATE VIEW templates_all" +  VIEW_DEFINITION(TABLE_TEMPLATES));
      }

      if (oldVersion < 37) {
        db.execSQL("ALTER TABLE transactions add column number text");
        db.execSQL("ALTER TABLE paymentmethods add column is_numbered boolean default 0");
        val initialValues = ContentValues()
        initialValues.put("is_numbered", true);
        db.update("paymentmethods", CONFLICT_NONE, initialValues, "label = ?", arrayOf("CHEQUE"));
      }

      if (oldVersion < 38) {
        db.execSQL("ALTER TABLE templates add column plan_id integer");
        db.execSQL("ALTER TABLE templates add column plan_execution boolean default 0");
      }

      if (oldVersion < 39) {
        //      db.execSQL("CREATE VIEW transactions_extended" + VIEW_DEFINITION_EXTENDED(TABLE_TRANSACTIONS) + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED + ";");
        //      db.execSQL("CREATE VIEW templates_extended" +  VIEW_DEFINITION_EXTENDED(TABLE_TEMPLATES));
        db.execSQL("CREATE TABLE currency (_id integer primary key autoincrement, code text unique not null);");
        insertCurrencies(db);
      }

      if (oldVersion < 40) {
        //added currency to extended view
        db.execSQL("DROP VIEW IF EXISTS transactions_extended");
        db.execSQL("DROP VIEW IF EXISTS templates_extended");
        //      db.execSQL("CREATE VIEW transactions_extended" + VIEW_DEFINITION_EXTENDED(TABLE_TRANSACTIONS) + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED + ";");
        //      db.execSQL("CREATE VIEW templates_extended" +  VIEW_DEFINITION_EXTENDED(TABLE_TEMPLATES));
      }

      if (oldVersion < 41) {
        db.execSQL("CREATE TABLE planinstance_transaction " +
            "(template_id integer references templates(_id), " +
            "instance_id integer, " +
            "transaction_id integer references transactions(_id), " +
            "primary key (instance_id,transaction_id));");
      }

      if (oldVersion < 42) {
        //migrate date field to unix time stamp (UTC)
        db.execSQL("ALTER TABLE transactions RENAME to transactions_old");
        db.execSQL("CREATE TABLE transactions (" +
            " _id integer primary key autoincrement," +
            " comment text, date datetime not null," +
            " amount integer not null," +
            " cat_id integer references categories(_id)," +
            " account_id integer not null references accounts(_id)," +
            " payee_id integer references payee(_id)," +
            " transfer_peer integer references transactions(_id)," +
            " transfer_account integer references accounts(_id)," +
            " method_id integer references paymentmethods(_id)," +
            " parent_id integer references transactions(_id)," +
            " status integer default 0," +
            " cr_status text not null check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED')) default 'RECONCILED'," +
            " number text)");
        db.execSQL("INSERT INTO transactions " +
            "(_id,comment,date,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,parent_id,status,cr_status,number) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "strftime('%s',date,'utc'), " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "payee_id, " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "parent_id," +
            "status," +
            "cr_status, " +
            "number " +
            "FROM transactions_old");
        db.execSQL("DROP TABLE transactions_old");
      }

      if (oldVersion < 43) {
        db.execSQL("UPDATE accounts set currency = 'ZMW' WHERE currency = 'ZMK'");
        db.execSQL("UPDATE currency set code = 'ZMW' WHERE code = 'ZMK'");
      }

      if (oldVersion < 44) {
        //add ON DELETE CASCADE
        //accounts table sort_key column
        db.execSQL("ALTER TABLE planinstance_transaction RENAME to planinstance_transaction_old");
        db.execSQL("CREATE TABLE planinstance_transaction " +
            "(template_id integer references templates(_id) ON DELETE CASCADE, " +
            "instance_id integer, " +
            "transaction_id integer references transactions(_id) ON DELETE CASCADE, " +
            "primary key (instance_id,transaction_id));");
        db.execSQL("INSERT INTO planinstance_transaction " +
            "(template_id,instance_id,transaction_id)" +
            "SELECT " +
            "template_id,instance_id,transaction_id FROM planinstance_transaction_old");
        db.execSQL("DROP TABLE planinstance_transaction_old");
        db.execSQL("ALTER TABLE transactions RENAME to transactions_old");
        db.execSQL("CREATE TABLE transactions (" +
            " _id integer primary key autoincrement," +
            " comment text, date datetime not null," +
            " amount integer not null," +
            " cat_id integer references categories(_id)," +
            " account_id integer not null references accounts(_id) ON DELETE CASCADE," +
            " payee_id integer references payee(_id)," +
            " transfer_peer integer references transactions(_id)," +
            " transfer_account integer references accounts(_id)," +
            " method_id integer references paymentmethods(_id)," +
            " parent_id integer references transactions(_id) ON DELETE CASCADE," +
            " status integer default 0," +
            " cr_status text not null check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED')) default 'RECONCILED'," +
            " number text)");
        db.execSQL("INSERT INTO transactions " +
            "(_id,comment,date,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,parent_id,status,cr_status,number) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "date, " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "payee_id, " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "parent_id," +
            "status," +
            "cr_status, " +
            "number " +
            "FROM transactions_old");
        db.execSQL("DROP TABLE transactions_old");
        db.execSQL("ALTER TABLE templates RENAME to templates_old");
        db.execSQL("CREATE TABLE templates (" +
            " _id integer primary key autoincrement," +
            " comment text," +
            " amount integer not null," +
            " cat_id integer references categories(_id)," +
            " account_id integer not null references accounts(_id) ON DELETE CASCADE," +
            " payee_id integer references payee(_id)," +
            " transfer_peer boolean default 0," +
            " transfer_account integer references accounts(_id) ON DELETE CASCADE," +
            " method_id integer references paymentmethods(_id)," +
            " title text not null," +
            " usages integer default 0," +
            " plan_id integer, " +
            " plan_execution boolean default 0, " +
            " unique(account_id,title));");
        db.execSQL("INSERT INTO templates " +
            "(_id,comment,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,title,usages,plan_id,plan_execution) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "payee_id, " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "title," +
            "usages, " +
            "plan_id, " +
            "plan_execution " +
            "FROM templates_old");
        db.execSQL("ALTER TABLE accounts add column sort_key integer");
      }

      if (oldVersion < 45) {
        db.execSQL("ALTER TABLE accounts add column exclude_from_totals boolean default 0");
        //added  to extended view
        db.execSQL("DROP VIEW IF EXISTS transactions_extended");
        db.execSQL("DROP VIEW IF EXISTS templates_extended");
        //      db.execSQL("CREATE VIEW transactions_extended" + VIEW_DEFINITION_EXTENDED(TABLE_TRANSACTIONS) + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED + ";");
        //      db.execSQL("CREATE VIEW templates_extended" +  VIEW_DEFINITION_EXTENDED(TABLE_TEMPLATES));
      }

      if (oldVersion < 46) {
        db.execSQL("ALTER TABLE payee add column name_normalized text");
        val c = db.query("payee", arrayOf("_id", "name"), null, null, null, null, null, null);
        if (c.moveToFirst()) {
          val v = ContentValues()
          while (c.getPosition() < c.getCount()) {
            v.put("name_normalized", Utils.normalize(c.getString(1)));
            db.update("payee", CONFLICT_NONE, v, "_id = " + c.getLong(0), null);
            c.moveToNext();
          }
        }
        c.close();
      }

      if (oldVersion < 47) {
        db.execSQL("ALTER TABLE templates add column uuid text");
        db.execSQL(EVENT_CACHE_CREATE);
      }

      if (oldVersion < 48) {
        //added method_label to extended view

        if (oldVersion < 47) {
          val projection = arrayOf(
              "templates._id",
              "amount",
              "comment",
              "cat_id",
              "CASE WHEN " +
                  "  " + "transfer_peer" + " " +
                  " THEN " +
                  "  (SELECT " + "label" + " FROM " + "accounts" + " WHERE " + "_id" + " = " + "transfer_account" + ") " +
                  " ELSE " +
                  " CASE WHEN " +
                  " (SELECT " + "parent_id" + " FROM " + "categories" + " WHERE " + "_id" + " = " + "cat_id" + ") " +
                  " THEN " +
                  " (SELECT " + "label" + " FROM " + "categories" + " WHERE " + "_id" + " = " +
                  " (SELECT " + "parent_id" + " FROM " + "categories" + " WHERE " + "_id" + " = " + "cat_id" + ")) " +
                  "  || ' : ' || " +
                  " (SELECT " + "label" + " FROM " + "categories" + " WHERE " + "_id" + " = " + "cat_id" + ") " +
                  " ELSE" +
                  " (SELECT " + "label" + " FROM " + "categories" + " WHERE " + "_id" + " = " + "cat_id" + ") " +
                  " END " +
                  " END AS  " + "label",
              "name",
              "transfer_peer",
              "transfer_account",
              "account_id",
              "method_id",
              "paymentmethods.label AS method_label",
              "title",
              "plan_id",
              "plan_execution",
              "uuid",
              "currency"
          );
          val q: SupportSQLiteQuery = SupportSQLiteQueryBuilder
                  .builder("templates LEFT JOIN payee ON payee_id = payee._id" +
              " LEFT JOIN accounts ON account_id = accounts._id" +
              " LEFT JOIN paymentmethods ON method_id = paymentmethods._id").columns(projection).create();
          db.query(q).use { c ->
            if (c.moveToFirst()) {
              val templateValues = ContentValues()
              while (c.getPosition() < c.getCount()) {
                templateValues.put("uuid", generateUuid());
                val templateId = c.getLong(c.getColumnIndexOrThrow("_id"));
                db.update("templates", CONFLICT_NONE, templateValues, "_id = " + templateId, null);
                c.moveToNext();
              }
            }
          }
        }
      }

      if (oldVersion < 49) {
        //forgotten to drop in previous upgrade
        db.execSQL("DROP TABLE IF EXISTS templates_old");
      }

      if (oldVersion < 50) {
        db.execSQL("ALTER TABLE transactions add column picture_id text");
        db.execSQL("DROP TABLE IF EXISTS feature_used");
      }

      if (oldVersion < 51) {
        val pictureDir = PictureDirHelper.getPictureDir(context, false);
        if (!pictureDir.exists()) {
          CrashHandler.report(Exception("Unable to calculate pictureDir during upgrade"));
        }
        //if pictureDir does not exist, we use its URI nonetheless, in order to have the data around
        //for potential trouble handling
        val prefix = Uri.fromFile(pictureDir).toString() + "/";
        val postfix = ".jpg";
        //if picture_id concat expression will also be null
        db.execSQL("UPDATE transactions set picture_id = '" + prefix + "'||picture_id||'" + postfix + "'");

        db.execSQL("CREATE TABLE stale_uris ( picture_id text);");
        db.execSQL("CREATE TRIGGER cache_stale_uri BEFORE DELETE ON transactions WHEN old.picture_id NOT NULL " +
            " BEGIN INSERT INTO stale_uris VALUES (old.picture_id); END");
      }

      if (oldVersion < 52) {
        db.execSQL("CREATE INDEX transactions_cat_id_index on transactions(cat_id)");
        db.execSQL("CREATE INDEX templates_cat_id_index on templates(cat_id)");
      }

      if (oldVersion < 53) {
        //add VOID status
        db.execSQL("ALTER TABLE transactions RENAME to transactions_old");
        db.execSQL("CREATE TABLE " + "transactions" + "( " +
            "_id" + " integer primary key autoincrement, " +
            "comment" + " text, " +
            "date" + " datetime not null, " +
            "amount" + " integer not null, " +
            "cat_id" + " integer references " + "categories" + "(" + "_id" + "), " +
            "account_id" + " integer not null references " + "accounts" + "(" + "_id" + ") ON DELETE CASCADE," +
            "payee_id" + " integer references " + "payee" + "(" + "_id" + "), " +
            "transfer_peer" + " integer references " + "transactions" + "(" + "_id" + "), " +
            "transfer_account" + " integer references " + "accounts" + "(" + "_id" + ")," +
            "method_id" + " integer references " + "paymentmethods" + "(" + "_id" + ")," +
            "parent_id" + " integer references " + "transactions" + "(" + "_id" + ") ON DELETE CASCADE, " +
            "status" + " integer default 0, " +
            "cr_status" + " text not null check (" + "cr_status" + " in ('UNRECONCILED','CLEARED','RECONCILED','VOID')) default 'RECONCILED', " +
            "number" + " text, " +
            "picture_id" + " text);");
        db.execSQL("INSERT INTO transactions " +
            "(_id,comment,date,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,parent_id,status,cr_status,number,picture_id) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "date, " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "payee_id, " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "parent_id," +
            "status," +
            "cr_status, " +
            "number, " +
            "picture_id " +
            "FROM transactions_old");
        db.execSQL("DROP TABLE transactions_old");
        db.execSQL("CREATE TRIGGER cache_stale_uri BEFORE DELETE ON transactions WHEN old.picture_id NOT NULL " +
            " BEGIN INSERT INTO stale_uris VALUES (old.picture_id); END");
        db.execSQL("CREATE INDEX transactions_cat_id_index on transactions(cat_id)");
      }

      if (oldVersion < 54) {
        db.execSQL("DROP TRIGGER cache_stale_uri");
        db.execSQL("CREATE TRIGGER cache_stale_uri " +
            "AFTER DELETE ON " + "transactions" + " " +
            "WHEN old." + "picture_id" + " NOT NULL " +
            "AND NOT EXISTS " +
            "(SELECT 1 FROM " + "transactions" + " " +
            "WHERE " + "picture_id" + " = old." + "picture_id" + ") " +
            "BEGIN INSERT INTO " + "stale_uris" + " VALUES (old." + "picture_id" + "); END");
        //all Accounts with old default color are updated to the new one
        db.execSQL(String.format(Locale.US, "UPDATE accounts set color = %d WHERE color = %d", 0xff009688, 0xff99CC00));
      }

      if (oldVersion < 55) {
        db.execSQL("ALTER TABLE categories add column label_normalized text");
        val c = db.query("categories", arrayOf("_id", "label"), null, null, null, null, null, null);
        if (c.moveToFirst()) {
          val v = ContentValues()
          while (c.getPosition() < c.getCount()) {
            v.put("label_normalized", Utils.normalize(c.getString(1)));
            db.update("categories", CONFLICT_NONE, v, "_id = " + c.getLong(0), null);
            c.moveToNext();
          }
        }
        c.close();
      }

      if (oldVersion < 56) {
        db.execSQL("ALTER TABLE templates add column last_used datetime");
        db.execSQL("ALTER TABLE categories add column last_used datetime");
        db.execSQL("ALTER TABLE accounts add column last_used datetime");
//        db.execSQL("CREATE TRIGGER sort_key_default AFTER INSERT ON accounts " +
//            "BEGIN UPDATE accounts SET sort_key = (SELECT coalesce(max(sort_key),0) FROM accounts) + 1 " +
//            "WHERE _id = NEW._id; END");
        //The sort key could be set by user in previous versions, now it is handled internally
        val c = db.query("accounts", arrayOf("_id", "sort_key"), null, null, null, null, "sort_key ASC", null);
        var hasAccountSortKeySet = false;
        if (c.moveToFirst()) {
          val v = ContentValues()
          while (c.getPosition() < c.getCount()) {
            v.put("sort_key", c.getPosition() + 1);
            db.update("accounts", CONFLICT_NONE, v, "_id = ?", arrayOf(c.getString(0)));
            if (c.getInt(1) != 0) hasAccountSortKeySet = true;
            c.moveToNext();
          }
        }
        c.close();
        val legacy = prefHandler.getString(PrefKey.SORT_ORDER_LEGACY, "USAGES");
        prefHandler.putString(PrefKey.SORT_ORDER_TEMPLATES, legacy);
        prefHandler.putString(PrefKey.SORT_ORDER_CATEGORIES, legacy);
        prefHandler.putString(PrefKey.SORT_ORDER_ACCOUNTS, if (hasAccountSortKeySet) "CUSTOM" else legacy);
        prefHandler.remove(PrefKey.SORT_ORDER_LEGACY);
      }

      if (oldVersion < 57) {
        //fix custom app uris
        try {
          if (CALENDAR.hasPermission(context)) {
            val c = db.query("templates", arrayOf("_id", "plan_id"), "plan_id IS NOT null", null, null, null, null, null);
            if (c.moveToFirst()) {
              while (!c.isAfterLast()) {
                updateCustomAppUri(
                        context,
                        c.getLong(1),
                        c.getLong(0)
                );
                c.moveToNext();
              }
            }
            c.close();
          }
        } catch (e: Exception) {
          //we have seen updateCustomAppUri fail, this should not prevent the database upgrade
          CrashHandler.report(e);
        }

        //Drop unique constraint on templates

        db.execSQL("ALTER TABLE templates RENAME to templates_old");
        db.execSQL("CREATE TABLE templates (" +
            " _id integer primary key autoincrement," +
            " comment text," +
            " amount integer not null," +
            " cat_id integer references categories(_id)," +
            " account_id integer not null references accounts(_id) ON DELETE CASCADE," +
            " payee_id integer references payee(_id)," +
            " transfer_peer boolean default 0," +
            " transfer_account integer references accounts(_id) ON DELETE CASCADE," +
            " method_id integer references paymentmethods(_id)," +
            " title text not null," +
            " usages integer default 0," +
            " plan_id integer, " +
            " plan_execution boolean default 0, " +
            " uuid text, " +
            " last_used datetime);");
        db.execSQL("INSERT INTO templates " +
            "(_id,comment,amount,cat_id,account_id,payee_id,transfer_peer,transfer_account,method_id,title,usages,plan_id,plan_execution,uuid,last_used) " +
            "SELECT " +
            "_id, " +
            "comment, " +
            "amount, " +
            "cat_id, " +
            "account_id, " +
            "payee_id, " +
            "transfer_peer, " +
            "transfer_account, " +
            "method_id," +
            "title," +
            "usages, " +
            "plan_id, " +
            "plan_execution, uuid, last_used " +
            "FROM templates_old");
        db.execSQL("DROP TABLE templates_old");
        //refreshViews1(db);
      }

      if (oldVersion < 58) {
        //cache fraction digits
        val c = db.query("SELECT distinct currency from accounts");
        if (c.moveToFirst()) {
          val currencyContext = (context.applicationContext as MyApplication).appComponent.currencyContext();
          while (!c.isAfterLast()) {
            val code = c.getString(0);
            with(BaseTransactionProvider.Companion) {
              db.storeFractionDigits(code, currencyContext.get(code).fractionDigits);
            }
            c.moveToNext();
          }
        }
        c.close();
      }

      if (oldVersion < 59) {
        db.execSQL("ALTER TABLE transactions add column uuid text");
        db.execSQL("CREATE UNIQUE INDEX transactions_account_uuid ON transactions(account_id,uuid,status)");
        db.execSQL("ALTER TABLE accounts add column sync_account_name text");
        db.execSQL("ALTER TABLE accounts add column sync_sequence_local integer default 0");
        db.execSQL("ALTER TABLE accounts add column sync_from_adapter integer default 0");
        db.execSQL("ALTER TABLE accounts add column uuid text");
        db.execSQL("CREATE UNIQUE INDEX accounts_uuid ON accounts(uuid)");
        db.execSQL("CREATE TABLE changes ( account_id integer not null references accounts(_id) ON DELETE CASCADE,type text not null check (type in ('created','updated','deleted')), sync_sequence_local integer, uuid text, timestamp datetime DEFAULT (strftime('%s','now')), parent_uuid text, comment text, date datetime, amount integer, cat_id integer references categories(_id) ON DELETE SET NULL, payee_id integer references payee(_id) ON DELETE SET NULL, transfer_account integer references accounts(_id) ON DELETE SET NULL,method_id integer references paymentmethods(_id),cr_status text check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED','VOID')),number text, picture_id text)");
        //createOrRefreshChangelogTriggers(db);
        db.execSQL("CREATE TRIGGER insert_increase_category_usage AFTER INSERT ON transactions WHEN new.cat_id IS NOT NULL AND new.cat_id != 0 BEGIN UPDATE categories SET usages = usages + 1, last_used = strftime('%s', 'now')  WHERE _id IN (new.cat_id , (SELECT parent_id FROM categories WHERE _id = new.cat_id)); END;");
        db.execSQL("CREATE TRIGGER update_increase_category_usage AFTER UPDATE ON transactions WHEN new.cat_id IS NOT NULL AND (old.cat_id IS NULL OR new.cat_id != old.cat_id) BEGIN UPDATE categories SET usages = usages + 1, last_used = strftime('%s', 'now')  WHERE _id IN (new.cat_id , (SELECT parent_id FROM categories WHERE _id = new.cat_id)); END;");
        db.execSQL("CREATE TRIGGER insert_increase_account_usage AFTER INSERT ON transactions WHEN new.parent_id IS NULL BEGIN UPDATE accounts SET usages = usages + 1, last_used = strftime('%s', 'now')  WHERE _id = new.account_id; END;");
        db.execSQL("CREATE TRIGGER update_increase_account_usage AFTER UPDATE ON transactions WHEN new.parent_id IS NULL AND new.account_id != old.account_id AND (old.transfer_account IS NULL OR new.account_id != old.transfer_account) BEGIN UPDATE accounts SET usages = usages + 1, last_used = strftime('%s', 'now')  WHERE _id = new.account_id; END;");
        //db.execSQL("CREATE TRIGGER update_account_sync_null AFTER UPDATE ON accounts WHEN new.sync_account_name IS NULL AND old.sync_account_name IS NOT NULL BEGIN UPDATE accounts SET sync_sequence_local = 0 WHERE _id = old._id; DELETE FROM changes WHERE account_id = old._id; END;");
        //refreshViews2(db);
      }

      if (oldVersion < 60) {
        // Repair inconsistent uuids for transfers
        db.execSQL("UPDATE transactions set uuid = (select uuid from transactions peers where peers._id = transactions.transfer_peer) where transfer_peer > _id");
      }

      if (oldVersion < 61) {
        //Repair failed uuid seeding of changes
        db.execSQL("UPDATE accounts set sync_sequence_local = 0 where _id in (select distinct account_id from changes where uuid is null)");
        db.execSQL("DELETE FROM changes where account_id in (select distinct account_id from changes where uuid is null)");

        //force changes to have uuid
        db.execSQL("ALTER TABLE changes RENAME to changes_old");
        db.execSQL("CREATE TABLE changes ( account_id integer not null references accounts(_id) ON DELETE CASCADE,type text not null check (type in ('created','updated','deleted')), sync_sequence_local integer, uuid text not null, timestamp datetime DEFAULT (strftime('%s','now')), parent_uuid text, comment text, date datetime, amount integer, cat_id integer references categories(_id) ON DELETE SET NULL, payee_id integer references payee(_id) ON DELETE SET NULL, transfer_account integer references accounts(_id) ON DELETE SET NULL,method_id integer references paymentmethods(_id),cr_status text check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED','VOID')),number text, picture_id text)");
        db.execSQL("INSERT INTO changes " +
            "(account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id)" +
            "SELECT account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id FROM changes_old");
        db.execSQL("DROP TABLE changes_old");
      }

      //if (oldVersion < 62) {
        //refreshViewsExtended(db);
      //}

      if (oldVersion < 63) {
        db.execSQL("CREATE TABLE _sync_state (status integer)");
        //createOrRefreshChangelogTriggers(db);
      }
      TransactionProvider.pauseChangeTrigger(db);

      if (oldVersion < 64) {
        val initialValues = ContentValues()
        initialValues.put("code", CurrencyEnum.BYN.name);
        //will log SQLiteConstraintException if value already exists in table
        db.insert("currency", CONFLICT_IGNORE, initialValues);
      }

      if (oldVersion < 65) {
        //unfortunately we have to drop information about canceled instances
        db.delete("planinstance_transaction", "transaction_id is null", null);
        //we update instance_id to negative numbers, in order to prevent Conflict, which would araise
        //in the rare case where an existing instance_id equals a newly calculated one
        db.execSQL("update planinstance_transaction set instance_id = - rowid");
        val c = db.query("SELECT rowid, (SELECT date from transactions where _id = transaction_id) FROM planinstance_transaction");
        if (c.moveToFirst()) {
          val v = ContentValues()
          while (c.getPosition() < c.getCount()) {
            val rowId = c.getString(0);
            var date = c.getLong(1);
            val whereClause = "rowid = ?";
            val whereArgs = arrayOf(rowId);
            //This will be correct only for instances where date has not been edited by user, but it is the best we can do
            v.put("instance_id", CalendarProviderProxy.calculateId(date * 1000));
            try {
              db.update("planinstance_transaction", CONFLICT_NONE, v, whereClause, whereArgs);
            } catch (e: Exception) {
              CrashHandler.report(e);
            }
            c.moveToNext();
          }
        }
        c.close();
      }

      if (oldVersion < 66) {
        db.execSQL(String.format(Locale.ROOT, "CREATE TABLE %s (%s text unique not null, %s text unique not null);", "settings", "key", "value"));
      }

      if (oldVersion < 67) {
        db.delete("planinstance_transaction", "instance_id < 0", null);
        db.execSQL("ALTER TABLE planinstance_transaction RENAME to planinstance_transaction_old");
        db.execSQL("CREATE TABLE planinstance_transaction " +
            "(template_id integer references templates(_id) ON DELETE CASCADE, " +
            "instance_id integer, " +
            "transaction_id integer unique references transactions(_id) ON DELETE CASCADE);");
        db.execSQL("INSERT INTO planinstance_transaction " +
            "(template_id,instance_id,transaction_id)" +
            "SELECT " +
            "template_id,instance_id,transaction_id FROM planinstance_transaction_old");
        db.execSQL("DROP TABLE planinstance_transaction_old");
      }

      if (oldVersion < 68) {
        db.execSQL("ALTER TABLE templates RENAME to templates_old");
        db.execSQL("CREATE TABLE templates ( _id integer primary key autoincrement, comment text, " +
            "amount integer not null, cat_id integer references categories(_id), " +
            "account_id integer not null references accounts(_id) ON DELETE CASCADE," +
            "payee_id integer references payee(_id), " +
            "transfer_account integer references accounts(_id) ON DELETE CASCADE," +
            "method_id integer references paymentmethods(_id), title text not null, " +
            "usages integer default 0, plan_id integer, plan_execution boolean default 0, uuid text, " +
            "last_used datetime," +
            "parent_id integer references templates(_id) ON DELETE CASCADE, " +
            "status integer default 0);");
        db.execSQL("INSERT INTO templates " +
            "(_id,comment,amount,cat_id,account_id,payee_id,transfer_account,method_id,title,usages,plan_id,plan_execution,uuid,last_used) " +
            "SELECT " +
            " _id,comment,amount,cat_id,account_id,payee_id,transfer_account,method_id,title,usages,plan_id,plan_execution,uuid,last_used " +
            "FROM templates_old");
        db.execSQL("DROP TABLE templates_old");
        db.execSQL("ALTER TABLE accounts RENAME to accounts_old");
        db.execSQL("CREATE TABLE accounts (_id integer primary key autoincrement, label text not null, " +
            "opening_balance integer, description text, currency text not null, " +
            "type text not null check (type in ('CASH','BANK','CCARD','ASSET','LIABILITY')) default 'CASH', " +
            "color integer default -3355444, " +
            "grouping text not null check (grouping in ('NONE','DAY','WEEK','MONTH','YEAR')) default 'NONE', " +
            "usages integer default 0, last_used datetime, sort_key integer, sync_account_name text, " +
            "sync_sequence_local integer default 0, exclude_from_totals boolean default 0, " +
            "uuid text);");
        db.execSQL("INSERT INTO accounts " +
            "(_id,label,opening_balance,description,currency,type,color,grouping,usages,last_used,sort_key,sync_account_name,sync_sequence_local,exclude_from_totals,uuid) " +
            " SELECT " +
            " _id,label,opening_balance,description,currency,type,color,grouping,usages,last_used,sort_key,sync_account_name,sync_sequence_local,exclude_from_totals,uuid " +
            "FROM accounts_old");
        db.execSQL("DROP TABLE accounts_old");
        //createOrRefreshViews(db);

        db.execSQL("CREATE TRIGGER protect_split_transaction BEFORE DELETE ON categories " +
            " WHEN (OLD._id = 0)" +
            " BEGIN SELECT RAISE (FAIL, 'split category can not be deleted'); " +
            " END;");
      }

      if (oldVersion < 69) {
        //repair missed trigger recreation
        //db.createOrRefreshAccountTriggers();
        //while trigger was not set new accounts were added without sort key leading to crash
        //https://github.com/mtotschnig/MyExpenses/issues/420
        //we now set sort_key again for all accounts trying to preserve existing order
        val c = db.query("accounts", arrayOf("_id"), null, null, null, null, "sort_key ASC", null);
        if (c.moveToFirst()) {
          val v = ContentValues()
          while (c.getPosition() < c.getCount()) {
            v.put("sort_key", c.getPosition() + 1);
            db.update("accounts", CONFLICT_NONE, v, "_id = ?", arrayOf(c.getString(0)));
            c.moveToNext();
          }
        }
        c.close();
      }

      if (oldVersion < 70) {
        db.execSQL("ALTER TABLE accounts add column sort_direction text not null check (sort_direction in " +
            "('ASC','DESC')) default 'DESC'");
      }

      if (oldVersion < 71) {
        db.execSQL("CREATE TABLE account_exchangerates (account_id integer not null references accounts(_id) ON DELETE CASCADE," +
            "currency_self text not null, currency_other text not null, exchange_rate real not null, " +
            "UNIQUE (account_id,currency_self,currency_other));");
        db.execSQL("ALTER TABLE transactions add column original_amount integer");
        db.execSQL("ALTER TABLE transactions add column original_currency text");
        db.execSQL("ALTER TABLE transactions add column equivalent_amount integer");
        db.execSQL("ALTER TABLE changes add column original_amount integer");
        db.execSQL("ALTER TABLE changes add column original_currency text");
        db.execSQL("ALTER TABLE changes add column equivalent_amount integer");
      }

      if (oldVersion < 72) {
        //add new change type
        db.execSQL("ALTER TABLE changes RENAME to changes_old");
        db.execSQL("CREATE TABLE changes ( account_id integer not null references accounts(_id) ON DELETE CASCADE, " +
            "type text not null check (type in ('created','updated','deleted','unsplit')), " +
            "sync_sequence_local integer, uuid text not null, timestamp datetime DEFAULT (strftime('%s','now')), " +
            "parent_uuid text, comment text, date datetime, " +
            "amount integer, original_amount integer, original_currency text, equivalent_amount integer, " +
            "cat_id integer references categories(_id) ON DELETE SET NULL, " +
            "payee_id integer references payee(_id) ON DELETE SET NULL, " +
            "transfer_account integer references accounts(_id) ON DELETE SET NULL, " +
            "method_id integer references paymentmethods(_id), " +
            "cr_status text check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED','VOID')), " +
            "number text, picture_id text)");
        db.execSQL("INSERT INTO changes " +
            "(account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id)" +
            "SELECT account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id FROM changes_old");
        db.execSQL("DROP TABLE changes_old");
      }

      if (oldVersion < 73) {
        db.execSQL("ALTER TABLE transactions add column value_date");
        db.execSQL("ALTER TABLE changes add column value_date");
      }

      if (oldVersion < 74) {
        db.execSQL("DROP TRIGGER IF EXISTS insert_change_log");
        db.execSQL("DROP TRIGGER IF EXISTS insert_after_update_change_log");
        db.execSQL("DROP TRIGGER IF EXISTS delete_after_update_change_log");
        db.execSQL("DROP TRIGGER IF EXISTS delete_change_log");
        db.execSQL("DROP TRIGGER IF EXISTS update_change_log");
        db.execSQL("update transactions set transfer_peer = (select _id from transactions peer where peer.transfer_peer = transactions._id) where transfer_peer is null;");
        //createOrRefreshTransactionTriggers(db);
      }

      if (oldVersion < 75) {
        //repair broken settings table
        db.execSQL("ALTER TABLE settings RENAME to settings_old");
        db.execSQL("CREATE TABLE settings (key text unique not null, value text);");
        db.execSQL("INSERT INTO settings (key, value) SELECT key, value from settings_old");
        db.execSQL("DROP TABLE settings_old");
      }

      if (oldVersion < 76) {
        db.execSQL("ALTER TABLE accounts add column criterion integer");
      }

      if (oldVersion < 77) {
        db.execSQL("DROP INDEX transactions_account_uuid");
        db.execSQL("CREATE UNIQUE INDEX transactions_account_uuid_index ON transactions(uuid,account_id,status)");
      }

      if (oldVersion < 78) {
        db.execSQL("ALTER TABLE categories add column color integer");
        val c = db.query("categories", arrayOf("_id"), "parent_id is null", null, null, null, KEY_USAGES, null);
        if (c.moveToFirst()) {
          val v = ContentValues()
          var count = 0;
          while (c.getPosition() < c.getCount()) {
            v.put(KEY_COLOR, MAIN_COLORS[count % MAIN_COLORS.size]);
            db.update("categories", CONFLICT_NONE, v, "_id = " + c.getLong(0), null);
            c.moveToNext();
            count++;
          }
        }
        c.close();
      }

      if (oldVersion < 79) {
        db.execSQL("DROP INDEX if exists transactions_account_uuid_index");
        db.execSQL("CREATE UNIQUE INDEX transactions_account_uuid_index ON transactions(account_id,uuid,status)");
      }

      if (oldVersion < 80) {
        db.execSQL("CREATE TABLE budgets (_id integer primary key autoincrement," +
            "grouping text not null check (grouping in ('NONE','DAY','WEEK','MONTH','YEAR')), budget integer not null, " +
            "account_id integer references accounts(_id) ON DELETE CASCADE, " +
            "currency text)");
        db.execSQL("CREATE TABLE budget_categories ( " +
            "budget_id integer references budgets(_id) ON DELETE CASCADE, " +
            "cat_id integer references categories(_id), " +
            "budget integer not null, " +
            "primary key (budget_id,cat_id));");
        db.execSQL("ALTER TABLE currency add column grouping text not null check (grouping in " +
            "('NONE','DAY','WEEK','MONTH','YEAR')) default 'NONE'");
        val c = db.query("SELECT distinct currency from accounts");
        if (c.moveToFirst()) {
          val GROUPING_PREF_PREFIX = "AGGREGATE_GROUPING_";
          val settings = prefHandler.sharedPreferences
          val editor = settings.edit()
          var updated = false;
          while (!c.isAfterLast()) {
            val currency = c.getString(0);
            val key = GROUPING_PREF_PREFIX + currency;
            val grouping = settings.getString(key, "NONE");
            if (!grouping.equals("NONE")) {
              val initialValues = ContentValues()
              initialValues.put("grouping", grouping);
              try {
                db.update("currency", CONFLICT_NONE, initialValues, "code = ?", arrayOf(currency));
                editor.remove(key);
                updated = true;
              } catch (e: Exception) {
                //since this setting is not critical, we can live with failure of migration
                CrashHandler.report(e);
              }
            }
            c.moveToNext();
          }
          if (updated) {
            editor.apply();
          }
        }
        c.close();
      }

      if (oldVersion < 81) {
        db.execSQL("ALTER TABLE currency add column label text");
        //add foreign key link to currency table
        db.execSQL("ALTER TABLE accounts RENAME to accounts_old");
        db.execSQL("CREATE TABLE accounts (_id integer primary key autoincrement, label text not null, " +
            "opening_balance integer, description text, currency text not null references currency (code), " +
            "type text not null check (type in ('CASH','BANK','CCARD','ASSET','LIABILITY')) default 'CASH', " +
            "color integer default -3355444, " +
            "grouping text not null check (grouping in ('NONE','DAY','WEEK','MONTH','YEAR')) default 'NONE', " +
            "usages integer default 0, last_used datetime, sort_key integer, sync_account_name text, " +
            "sync_sequence_local integer default 0, exclude_from_totals boolean default 0, " +
            "uuid text, sort_direction text not null check (sort_direction  in ('ASC','DESC')) default 'DESC', criterion integer);");
        db.execSQL("INSERT INTO accounts " +
            "(_id,label,opening_balance,description,currency,type,color,grouping,usages,last_used,sort_key,sync_account_name,sync_sequence_local,exclude_from_totals,uuid,sort_direction,criterion) " +
            " SELECT " +
            " _id,label,opening_balance,description,currency,type,color,grouping,usages,last_used,sort_key,sync_account_name,sync_sequence_local,exclude_from_totals,uuid,sort_direction,criterion " +
            "FROM accounts_old");
        db.execSQL("DROP TABLE accounts_old");
      }

      //if (oldVersion < 82) {
        //db.createOrRefreshAccountTriggers();
      //}

      if (oldVersion < 83) {
        val auto_backup_cloud = prefHandler.sharedPreferences.getString("auto_backup_cloud", null);
        if (auto_backup_cloud != null) {
          val values = ContentValues(2)
          values.put("key", "auto_backup_cloud");
          values.put("value", auto_backup_cloud);
          db.insert("settings", CONFLICT_NONE, values);
        }
      }

      if (oldVersion < 84) {
        try {
          db.execSQL("CREATE UNIQUE INDEX budgets_type_account ON budgets(grouping,account_id)");
          db.execSQL("CREATE UNIQUE INDEX budgets_type_currency ON budgets(grouping,currency);");
        } catch (e: SQLException) {
          // We got one report where this failed, because there were already multiple budgets for
          // account /grouping pairs. At the moment, we silently live without the index.
          CrashHandler.report(e);
        }
      }

      if (oldVersion < 85) {
        db.execSQL("ALTER TABLE accounts add column hidden boolean default 0");
        db.execSQL("ALTER TABLE accounts add column sealed boolean default 0");
        db.createOrRefreshAccountSealedTrigger();
        //createOrRefreshTransactionSealedTriggers(db);
      }

/*
      if (oldVersion < 86) {
        db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_update");
        db.execSQL(TRANSACTIONS_SEALED_UPDATE_TRIGGER_CREATE);
      }
*/

      //if (oldVersion < 87) {
        //createOrRefreshTemplateViews(db);
      //}

      if (oldVersion < 88) {
        db.execSQL("ALTER TABLE categories add column icon string");
      }

      //if (oldVersion < 89) {
        //createOrRefreshViews(db);
      //}

      if (oldVersion < 90) {
        db.execSQL("ALTER TABLE budget_categories RENAME to budget_categories_old");
        db.execSQL("CREATE TABLE budget_categories (budget_id integer references budgets(_id) ON DELETE CASCADE, " +
            "cat_id integer references categories(_id) ON DELETE CASCADE, budget integer not null, " +
            "primary key (budget_id,cat_id))");
        db.execSQL("INSERT INTO budget_categories (budget_id,cat_id,budget) " +
            " SELECT  budget_id,cat_id,budget FROM budget_categories_old");
        db.execSQL("DROP TABLE budget_categories_old");
      }

      if (oldVersion < 91) {
        db.execSQL("ALTER TABLE budgets ADD COLUMN title text not null default ''");
        db.execSQL("ALTER TABLE budgets ADD COLUMN description text");
        db.execSQL("ALTER TABLE budgets ADD COLUMN start datetime");
        db.execSQL("ALTER TABLE budgets ADD COLUMN end datetime");
        db.execSQL("DROP INDEX if exists budgets_type_account");
        db.execSQL("DROP INDEX if exists budgets_type_currency");
        val c = db.query(
            table = "budgets",
            columns = arrayOf(
                "_id",
                String.format(Locale.ROOT, "coalesce(%1\$s, -(select %2\$s from %3\$s where %4\$s = %5\$s), %6\$d) AS %1\$s",
                    "account_id", "_id", "currency", "code", "budgets.currency", DataBaseAccount.HOME_AGGREGATE_ID),
                "grouping"
            )
        )
        if (c.moveToFirst()) {
          val settings = prefHandler.sharedPreferences
          val editor = settings.edit()
          while (c.getPosition() < c.getCount()) {
            val accountId = c.getLong(1)
            editor.remove(String.format(Locale.ROOT, "current_budgetType_%d", accountId));
            editor.putLong(String.format(Locale.ROOT, "defaultBudget_%d_%s", accountId, c.getString(2)), c.getLong(0));
            c.moveToNext();
          }
          editor.apply();
        }
        c.close();
      }

      if (oldVersion < 92) {
        db.execSQL("DROP VIEW IF EXISTS " + VIEW_CHANGES_EXTENDED);
        //method_id on delete set null
        db.execSQL("ALTER TABLE changes RENAME to changes_old");
        db.execSQL("CREATE TABLE changes ( account_id integer not null references accounts(_id) ON DELETE CASCADE, " +
            "type text not null check (type in ('created','updated','deleted','unsplit')), " +
            "sync_sequence_local integer, " +
            "uuid text not null," +
            "timestamp datetime DEFAULT (strftime('%s','now')), " +
            "parent_uuid text, " +
            "comment text, " +
            "date datetime, " +
            "value_date datetime, " +
            "amount integer, " +
            "original_amount integer, " +
            "original_currency text, " +
            "equivalent_amount integer, " +
            "cat_id integer references categories(_id) ON DELETE SET NULL, " +
            "payee_id integer references payee(_id) ON DELETE SET NULL, " +
            "transfer_account integer references accounts(_id) ON DELETE SET NULL, " +
            "method_id integer references paymentmethods(_id) ON DELETE SET NULL, " +
            "cr_status text check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED','VOID')), " +
            "number text," +
            "picture_id text)");
        db.execSQL("INSERT INTO changes " +
            "(account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, value_date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id)" +
            "SELECT account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, value_date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id FROM changes_old");
        db.execSQL("DROP TABLE changes_old");
        //db.execSQL("CREATE VIEW " + VIEW_CHANGES_EXTENDED + buildViewDefinitionExtended(TABLE_CHANGES));
      }

      //if (oldVersion < 93) {
        //on very recent versions of Sqlite renaming tables like done in upgrade to 92 breaks views AND triggers
        //createOrRefreshTransactionTriggers(db);
      //}

      //if (oldVersion < 94) {
        //db.createOrRefreshAccountTriggers();
      //}

/*      if (oldVersion < 95) {
        db.execSQL("DROP VIEW IF EXISTS " + VIEW_EXTENDED);
        db.execSQL("CREATE VIEW " + VIEW_EXTENDED + buildViewDefinitionExtended(TABLE_TRANSACTIONS) + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED + ";");
      }*/
/*      if (oldVersion < 96) {
        db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_update");
        db.execSQL(TRANSACTIONS_SEALED_UPDATE_TRIGGER_CREATE);
      }*/
      if (oldVersion < 97) {
        //This index has been lost after a table rename
        db.execSQL("CREATE INDEX IF NOT EXISTS templates_cat_id_index on templates(cat_id)");
        db.execSQL("CREATE INDEX IF NOT EXISTS budget_categories_cat_id_index on budget_categories(cat_id);");
      }
      if (oldVersion < 99) {
        db.execSQL("DROP VIEW IF EXISTS " + VIEW_CHANGES_EXTENDED);
        //add new change type
        db.execSQL("ALTER TABLE changes RENAME to changes_old");
        db.execSQL("CREATE TABLE changes ( account_id integer not null references accounts(_id) ON DELETE CASCADE, " +
            "type text not null check (type in ('created','updated','deleted','unsplit','metadata')), " +
            "sync_sequence_local integer, " +
            "uuid text not null," +
            "timestamp datetime DEFAULT (strftime('%s','now')), " +
            "parent_uuid text, " +
            "comment text, " +
            "date datetime, " +
            "value_date datetime, " +
            "amount integer, " +
            "original_amount integer, " +
            "original_currency text, " +
            "equivalent_amount integer, " +
            "cat_id integer references categories(_id) ON DELETE SET NULL, " +
            "payee_id integer references payee(_id) ON DELETE SET NULL, " +
            "transfer_account integer references accounts(_id) ON DELETE SET NULL, " +
            "method_id integer references paymentmethods(_id) ON DELETE SET NULL, " +
            "cr_status text check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED','VOID')), " +
            "number text," +
            "picture_id text)");
        db.execSQL("INSERT INTO changes " +
            "(account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, value_date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id)" +
            "SELECT account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, value_date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id FROM changes_old");
        db.execSQL("DROP TABLE changes_old");
        //db.execSQL("CREATE VIEW " + VIEW_CHANGES_EXTENDED + buildViewDefinitionExtended(TABLE_CHANGES));
        //createOrRefreshTransactionTriggers(db);
        //db.createOrRefreshAccountTriggers();
        //db.createOrRefreshAccountMetadataTrigger();
      }
/*      if (oldVersion < 100) {
        val initialValues = ContentValues()
        initialValues.put("code", CurrencyEnum.VEB.name);
        db.insert("currency", null, initialValues);
      }*/
      if (oldVersion < 102) {
        db.execSQL("CREATE TABLE tags (_id integer primary key autoincrement, label text UNIQUE not null)");
        db.execSQL("CREATE TABLE transactions_tags ( tag_id integer references tags(_id) ON DELETE CASCADE, transaction_id integer references transactions(_id) ON DELETE CASCADE, primary key (tag_id,transaction_id))");
        //createOrRefreshTransferTagsTriggers(db);
        db.execSQL("CREATE TABLE templates_tags ( tag_id integer references tags(_id) ON DELETE CASCADE, template_id integer references templates(_id) ON DELETE CASCADE, primary key (tag_id,template_id));");
        //createOrRefreshViews(db);
      }
      if (oldVersion < 103) {
        createOrRefreshTransferTagsTriggers(db);
      }
      if (oldVersion < 104) {
/*        db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_update");
        db.execSQL(TRANSACTIONS_SEALED_UPDATE_TRIGGER_CREATE);*/
        //repair uuids that got lost by bug
        repairTransferUuids(db);
      }
      if (oldVersion < 105) {
        //db.execSQL("DROP VIEW IF EXISTS " + VIEW_WITH_ACCOUNT);
        //db.execSQL(VIEW_WITH_ACCOUNT_DEFINITION);
      }
      if (oldVersion < 106) {
        //db.execSQL("DROP TRIGGER IF EXISTS update_change_log");
        //db.execSQL(TRANSACTIONS_UPDATE_TRIGGER_CREATE);
      }
      if (oldVersion < 107) {
        repairSplitPartDates(db);
      }
      if (oldVersion < 108) {
        db.execSQL("ALTER TABLE templates add column plan_execution_advance integer default 0");
      }
      if (oldVersion < 109) {
        db.execSQL("CREATE INDEX transactions_payee_id_index on transactions(payee_id)");
        db.execSQL("CREATE INDEX templates_payee_id_index on templates(payee_id)");
      }
      //if (oldVersion < 110) {
        //createOrRefreshTemplateViews(db);
      //}
      if (oldVersion < 111) {
        repairSplitPartDates(db);
      }
      if (oldVersion < 112) {
        var templateDefaultAction = prefHandler.requireString(PrefKey.TEMPLATE_CLICK_DEFAULT, "SAVE");
        if (!(templateDefaultAction.equals("SAVE") || templateDefaultAction.equals("EDIT"))) {
          templateDefaultAction = "SAVE";
        }
        db.execSQL(String.format(Locale.ROOT, "ALTER TABLE templates add column default_action text not null check (default_action in ('SAVE', 'EDIT')) default '%s'", templateDefaultAction));
      }
      if (oldVersion < 114) {
        repairTransferUuids(db);
      }
      if (oldVersion < 115) {
        db.execSQL("DROP VIEW IF EXISTS " + VIEW_CHANGES_EXTENDED);
        //add new change type
        db.execSQL("ALTER TABLE changes RENAME to changes_old");
        db.execSQL("CREATE TABLE changes ( account_id integer not null references accounts(_id) ON DELETE CASCADE, " +
            "type text not null check (type in ('created','updated','deleted','unsplit','metadata','link')), " +
            "sync_sequence_local integer, " +
            "uuid text not null," +
            "timestamp datetime DEFAULT (strftime('%s','now')), " +
            "parent_uuid text, " +
            "comment text, " +
            "date datetime, " +
            "value_date datetime, " +
            "amount integer, " +
            "original_amount integer, " +
            "original_currency text, " +
            "equivalent_amount integer, " +
            "cat_id integer references categories(_id) ON DELETE SET NULL, " +
            "payee_id integer references payee(_id) ON DELETE SET NULL, " +
            "transfer_account integer references accounts(_id) ON DELETE SET NULL, " +
            "method_id integer references paymentmethods(_id) ON DELETE SET NULL, " +
            "cr_status text check (cr_status in ('UNRECONCILED','CLEARED','RECONCILED','VOID')), " +
            "number text," +
            "picture_id text)");
        db.execSQL("INSERT INTO changes " +
            "(account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, value_date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id)" +
            "SELECT account_id, type, sync_sequence_local, uuid, timestamp, parent_uuid, comment, date, value_date, amount, original_amount, original_currency, equivalent_amount, cat_id, payee_id, transfer_account, method_id, cr_status, number, picture_id FROM changes_old");
        db.execSQL("DROP TABLE changes_old");
        //db.execSQL("CREATE VIEW " + VIEW_CHANGES_EXTENDED + buildViewDefinitionExtended(TABLE_CHANGES));
        //createOrRefreshTransactionTriggers(db);
        db.createOrRefreshAccountTriggers();
        db.createOrRefreshAccountMetadataTrigger();
      }
      if (oldVersion < 116) {
        db.execSQL("CREATE TABLE accounts_tags ( tag_id integer references tags(_id) ON DELETE CASCADE, account_id integer references accounts(_id) ON DELETE CASCADE, primary key (tag_id,account_id));");
      }
      if (oldVersion < 117) {
        db.upgradeTo117();
      }
      if (oldVersion < 118) {
        db.upgradeTo118();
      }
      if (oldVersion < 119) {
        db.upgradeTo119();
      }
      if (oldVersion < 120) {
        db.upgradeTo120();
      }
      //if (oldVersion < 121) {
        //createOrRefreshViews(db);
      //}
      if (oldVersion < 122) {
        db.upgradeTo122();
      }
/*      if (oldVersion < 123) {
        db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_update");
        db.execSQL(TRANSACTIONS_SEALED_UPDATE_TRIGGER_CREATE);
      }*/
      if (oldVersion < 124) {
        db.upgradeTo124();
      }
      if (oldVersion < 125) {
        db.upgradeTo125();
      }
      if (oldVersion < 126) {
        db.upgradeTo126();
      }
      //if (oldVersion < 127) {
        //createOrRefreshViews(db);
      //}
      if (oldVersion < 128) {
        db.upgradeTo128();
      }
      if (oldVersion < 129) {
        db.upgradeTo129();
      }
      if (oldVersion < 130) {
        db.upgradeTo130();
      }
      if (oldVersion < 131) {
        db.upgradeTo131();
      }
/*      if (oldVersion < 132) {
        createOrRefreshViews(db);
      }*/
      if (oldVersion < 133) {
        db.upgradeTo133();
      }
/*      if (oldVersion < 134) {
        createOrRefreshViews(db);
      }*/
      if (oldVersion < 135) {
        db.execSQL("ALTER TABLE categories add column uuid text");
        db.execSQL("CREATE UNIQUE INDEX categories_uuid ON categories(uuid)");
        insertUuidsForDefaultCategories(db, context.resources);
      }
      if (oldVersion < 136) {
        db.upgradeTo136();
      }
      if (oldVersion < 137) {
        db.createOrRefreshCategoryHierarchyTrigger();
      }
      if (oldVersion < 138) {
        db.execSQL("ALTER TABLE templates add column debt_id integer references debts (_id) ON DELETE SET NULL");
      }
      if (oldVersion < 139) {
        db.execSQL("ALTER TABLE debts add column equivalent_amount integer");
      }
/*      if (oldVersion < 141) {
        createOrRefreshViews(db);
      }*/
      if (oldVersion < 142) {
        db.execSQL("ALTER TABLE paymentmethods add column icon text");
        //createOrRefreshViews(db);
      }
      if (oldVersion < 143) {
        db.execSQL("ALTER TABLE accounts add column sort_by text default 'date'");
        db.execSQL("ALTER TABLE currency add column sort_by text default 'date'");
      }
      if (oldVersion < 144) {
        //due to bug #1235, we got transactions with dates as milliseconds
        db.execSQL("UPDATE transactions set date = date / 1000 WHERE date > 10000000000");
        db.execSQL("UPDATE transactions set value_date = value_date / 1000 WHERE value_date > 10000000000");
      }
      if (oldVersion < 145) {
        db.upgradeTo145();
      }
      if (oldVersion < 146) {
        db.execSQL("ALTER TABLE payee add column short_name text");
        db.execSQL(PAYEE_UNIQUE_INDEX);
        //createOrRefreshViews(db);
      }
      if (oldVersion < 147) {
        db.execSQL("ALTER TABLE payee add column parent_id integer references payee(_id) ON DELETE CASCADE");
        db.execSQL("update payee set short_name = null where short_name = ''");
        db.execSQL(PARTY_HIERARCHY_TRIGGER);
      }
      if (oldVersion < 148) {
        db.upgradeTo148();
        //createOrRefreshTransactionTriggers(db);
      }
      if (oldVersion < 149) {
        createOrRefreshTransactionSealedTriggers(db);
      }
/*      if (oldVersion < 150) {
        createOrRefreshViews(db);
      }*/
      if (oldVersion < 151) {
        db.execSQL("ALTER TABLE categories add column type integer");
        db.execSQL("UPDATE categories set type = 3 where _id != 0");
        //createOrRefreshViews(db);
        db.createCategoryTypeTriggers();
      }

      if (oldVersion < 152) {
        db.repairWithSealedAccountsAndDebts { db.execSQL("update transactions set cr_status = (select cr_status from transactions parent where parent._id = transactions.parent_id) where parent_id is not null") }
        db.execSQL(SPLIT_PART_CR_STATUS_TRIGGER_CREATE);
      }

      if (oldVersion < 153) {
        db.execSQL("DROP TRIGGER IF EXISTS category_type_update_type_main");
        db.execSQL(CATEGORY_TYPE_UPDATE_TRIGGER_MAIN);
        db.execSQL("UPDATE categories SET type = (SELECT type FROM categories parent WHERE parent._id = categories.parent_id) WHERE parent_id IN (SELECT _id FROM categories WHERE parent_id IS NULL)");
      }

/*      if (oldVersion < 154) {
        createOrRefreshViews(db);
      }*/

      if (oldVersion < 155) {
        db.upgradeTo155();
      }

      if (oldVersion < 156) {
        db.upgradeTo156();
      }

      if (oldVersion < 157) {
        db.upgradeTo157();
      }

      if (oldVersion < 158) {
        db.upgradeTo158();
      }

      if (oldVersion < 159) {
        db.upgradeTo159();
      }

      if (oldVersion < 160) {
        db.upgradeTo160();
      }

      if (oldVersion < 161) {
        db.upgradeTo161();
      }

      if (oldVersion < 162) {
        db.execSQL("alter table tags add column color integer default null");
        //createOrRefreshViews(db);
      }

      if (oldVersion < 163) {
        db.upgradeTo163();
      }
      //If oldVersion < 145, then attribute is already configured on current enum values
      if (oldVersion >= 145 && oldVersion < 164) {
        db.upgradeTo164();
      }

      if (oldVersion < 165) {
        db.upgradeTo165();
      }

      if (oldVersion < 166) {
        db.execSQL("alter table banks add column version integer");
        db.execSQL("UPDATE banks set version = 1");
      }

      if (oldVersion >= 145 && oldVersion < 167) {
        db.upgradeTo167();
      }

      if (oldVersion < 168) {
        db.upgradeTo168();
      }

      if (oldVersion < 169) {
        db.upgradeTo169();
      }

      if (oldVersion < 170) {
        db.upgradeTo170();
      }

      if (oldVersion < 171) {
        db.upgradeTo171();
      }

      if (oldVersion < 172) {
        db.execSQL(TRANSACTIONS_PARENT_ID_INDEX);
      }

      if (oldVersion < 173) {
        db.upgradeTo173();
        createOrRefreshTransactionTriggers(db);
        createOrRefreshViews(db);
      }

      if (oldVersion < 174) {
        db.execSQL(PRIORITIZED_PRICES_CREATE);
      }

      if (oldVersion < 175) {
       db.upgradeTo175();
      }

      if (oldVersion < 176) {
        createOrRefreshTemplateViews(db);
      }

      if (oldVersion < 177) {
        db.upgradeTo177();
      }

      if (oldVersion < 178) {
        db.upgradeTo178();
      }

      if (oldVersion < 179) {
        db.upgradeTo179();
      }

      if (oldVersion < 180) {
        db.upgradeTo180();
      }

      /*if (oldVersion < 181) {
        createOrRefreshViews(db);
      }*/

      if (oldVersion < 182) {
        db.upgradeTo182();
      }

      if (oldVersion < 183) {
        db.upgradeTo183();
      }

      /*if (oldVersion < 184) {
          createOrRefreshViews(db);
      }*/

      if (oldVersion < 185) {
        db.upgradeTo185();
      }

      if (oldVersion < 186) {
        db.upgradeTo186();
      }

      if (oldVersion < 187) {
        db.upgradeTo187();
      }

      if (oldVersion < 188) {
        createOrRefreshViews(db);
      }

      if (oldVersion < 189) {
        db.upgradeTo189();
      }

      if (oldVersion < 190) {
        db.upgradeTo190();
      }

      if (oldVersion < 191) {
        db.upgradeTo191();
      }

      if (oldVersion < 192) {
        db.upgradeTo192();
      }

      if (oldVersion < 193) {
        db.upgradeTo193();
      }

      if (oldVersion < 194) {
        db.upgradeTo194();
      }

      if (oldVersion < 195) {
        db.upgradeTo195();
      }

      if (oldVersion < 196) {
        db.upgradeTo196();
      }

      if (oldVersion < 197) {
        db.upgradeTo197();
      }

      TransactionProvider.resumeChangeTrigger(db)
    } catch (e: SQLException) {
      throw SQLiteUpgradeFailedException(oldVersion, newVersion, e)
    }
  }

  fun repairTransferUuids(db: SupportSQLiteDatabase) {
    try {
      db.repairWithSealedAccounts {
        db.execSQL("update transactions set uuid = (select uuid from transactions peer where peer._id=transactions.transfer_peer) where uuid is null and transfer_peer is not null;")
      }
    } catch (e: SQLException) {
      CrashHandler.report(e)
    }
  }

  fun repairSplitPartDates(db: SupportSQLiteDatabase) {
    db.repairWithSealedAccounts {
      db.execSQL("UPDATE transactions set date = (select date from transactions parents where _id = transactions.parent_id) where parent_id is not null")
    }
  }

  private fun createOrRefreshTransactionTriggers(db: SupportSQLiteDatabase) {
    db.createOrRefreshChangeLogTriggers()
    createOrRefreshTransactionSealedTriggers(db)
  }

  private fun createOrRefreshTransactionSealedTriggers(db: SupportSQLiteDatabase) {
    db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_insert")
    db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_update")
    db.execSQL("DROP TRIGGER IF EXISTS sealed_account_tranfer_update")
    db.execSQL("DROP TRIGGER IF EXISTS sealed_account_transaction_delete")
    db.execSQL(TRANSACTIONS_SEALED_INSERT_TRIGGER_CREATE)
    db.execSQL(TRANSACTIONS_SEALED_UPDATE_TRIGGER_CREATE)
    db.execSQL(TRANSFER_SEALED_UPDATE_TRIGGER_CREATE)
    db.execSQL(TRANSACTIONS_SEALED_DELETE_TRIGGER_CREATE)
  }

  private fun createOrRefreshViews(db: SupportSQLiteDatabase) {
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_COMMITTED)
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_ALL)
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_EXTENDED)
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_CHANGES_EXTENDED)
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_WITH_ACCOUNT)

    val viewExtended = buildViewDefinitionExtended(TABLE_TRANSACTIONS)
    val tagGroupBy = tagGroupBy(TABLE_TRANSACTIONS)
    val viewDefinition = buildViewDefinition(TABLE_TRANSACTIONS)
    db.execSQL("CREATE VIEW " + VIEW_COMMITTED + viewDefinition + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED  + tagGroupBy + ";")
    db.execSQL("CREATE VIEW " + VIEW_EXTENDED + viewExtended + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED)

    db.execSQL("CREATE VIEW " + VIEW_CHANGES_EXTENDED + buildViewDefinitionExtended(TABLE_CHANGES))
    db.execSQL(VIEW_WITH_ACCOUNT_DEFINITION)

    createOrRefreshTemplateViews(db)
  }

  private fun createOrRefreshTemplateViews(db: SupportSQLiteDatabase) {
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_TEMPLATES_ALL)
    db.execSQL("DROP VIEW IF EXISTS " + VIEW_TEMPLATES_EXTENDED)

    val viewTemplatesExtended = buildViewDefinitionExtended(TABLE_TEMPLATES)
    db.execSQL("CREATE VIEW " + VIEW_TEMPLATES_ALL + viewTemplatesExtended)
    db.execSQL("CREATE VIEW " + VIEW_TEMPLATES_EXTENDED + viewTemplatesExtended + " WHERE " + KEY_STATUS + " != " + STATUS_UNCOMMITTED + ";")
  }

  override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
    throw SQLiteDowngradeFailedException(oldVersion, newVersion)
  }

  class SQLiteDowngradeFailedException(oldVersion: Int, newVersion: Int) :
      SQLiteException(String.format(Locale.ROOT, "Downgrade not supported %d -> %d", oldVersion, newVersion))

  class SQLiteUpgradeFailedException(oldVersion: Int, newVersion: Int, e: SQLException?) :
      SQLiteException(String.format(Locale.ROOT, "Upgrade failed  %d -> %d", oldVersion, newVersion), e)
}
