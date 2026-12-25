package org.totschnig.myexpenses.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import org.totschnig.myexpenses.MyApplication
import org.totschnig.myexpenses.R
import org.totschnig.myexpenses.activity.LoansActivity
import org.totschnig.myexpenses.compose.commitments.formatCommitmentAmount
import org.totschnig.myexpenses.util.NotificationBuilderWrapper
import timber.log.Timber
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class LoanDueWorker(
    context: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(context, workerParameters) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        val todayKey = today.toString()

        // Notify at most once per calendar day
        if (prefs.getString(KEY_LAST_NOTIFIED_DAY, null) == todayKey) {
            return Result.success()
        }

        val app = applicationContext as MyApplication
        val repositoryLoan = app.appComponent.repositoryLoan()
        val repositoryCommitment = app.appComponent.repositoryCommitment()
        val repositoryCreditCard = app.appComponent.repositoryCreditCard()
        val notificationManager =
            applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val zone = ZoneId.systemDefault()
        val todayEnd = today.atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()
        val recentCutoff = today.minusDays(MAX_OVERDUE_NOTIFY_DAYS)
            .atStartOfDay(zone).toInstant().toEpochMilli()

        return try {
            val dueInstallments = repositoryLoan.getDueInstallments(todayEnd)
                .filter { it.installment.dueDate >= recentCutoff }
            val dueCommitments = repositoryCommitment.getDueCommitments(todayEnd)
                .filter { it.dueDate >= recentCutoff }
            val dueCcStatements = repositoryCreditCard.observeAllStatements().first()
                .filter { !it.isPaid && it.dueDate <= todayEnd && it.dueDate >= recentCutoff }

            Timber.i(
                "LoanDueWorker: ${dueInstallments.size} EMIs, ${dueCommitments.size} commitments, ${dueCcStatements.size} CC bills due"
            )

            val pendingLines = mutableListOf<String>()
            var totalDuePaise = 0L

            for (item in dueInstallments) {
                val installment = item.installment
                val loan = item.loan
                val accountLabel = item.accountLabel ?: "Linked Account"
                val formattedAmount = formatRupees(installment.totalAmount)

                if (loan.autoDebit && loan.linkedAccountId != null && loan.linkedAccountId > 0) {
                    val result = repositoryLoan.markInstallmentPaid(
                        installmentId = installment.id,
                        paidDate = System.currentTimeMillis(),
                        createTransaction = true
                    )
                    if (result.isSuccess) {
                        pendingLines.add("Auto-debited: ${loan.label} EMI #${installment.installmentNumber} ($formattedAmount)")
                    }
                } else {
                    totalDuePaise += installment.totalAmount
                    pendingLines.add("${loan.label} EMI #${installment.installmentNumber} • $formattedAmount")
                }
            }

            for (item in dueCommitments) {
                val commitment = item.commitment
                val formattedAmount = if (item.amount > 0L) formatRupees(item.amount) else "Variable"

                if (commitment.autoDebit && commitment.linkedAccountId != null && commitment.linkedAccountId > 0 && item.amount > 0L) {
                    val result = repositoryCommitment.markCommitmentPaid(
                        commitmentId = commitment.id,
                        paidDate = System.currentTimeMillis(),
                        createTransaction = true
                    )
                    if (result.isSuccess) {
                        pendingLines.add("Auto-debited: ${commitment.name} ($formattedAmount)")
                    }
                } else {
                    totalDuePaise += item.amount
                    pendingLines.add("${commitment.name} • $formattedAmount")
                }
            }

            for (stmt in dueCcStatements) {
                val label = stmt.accountLabel?.takeIf { it.isNotBlank() } ?: "Credit Card"
                totalDuePaise += stmt.totalDueAmount
                pendingLines.add("$label Bill • ${formatRupees(stmt.totalDueAmount)}")
            }

            val totalManualCount = dueInstallments.count { !it.loan.autoDebit } +
                dueCommitments.count { !it.commitment.autoDebit } +
                dueCcStatements.size

            if (pendingLines.size == 1 && totalManualCount == 1) {
                // Single due item: show focused notification with 1-tap Pay Now action
                val singleLoan = dueInstallments.firstOrNull { !it.loan.autoDebit }
                val singleCommitment = dueCommitments.firstOrNull { !it.commitment.autoDebit }
                if (singleLoan != null) {
                    postSingleLoanNotification(notificationManager, singleLoan)
                } else if (singleCommitment != null) {
                    postSingleCommitmentNotification(notificationManager, singleCommitment)
                }
            } else if (pendingLines.isNotEmpty()) {
                // Multiple items: post ONE clean grouped summary notification
                val openIntent = Intent(applicationContext, LoansActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val contentPendingIntent = PendingIntent.getActivity(
                    applicationContext,
                    NOTIFICATION_SUMMARY_ID,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val title = buildString {
                    append("${pendingLines.size} commitments due")
                    if (totalDuePaise > 0L) append(" • ${formatRupees(totalDuePaise)}")
                }
                val body = pendingLines.take(6).joinToString("\n") +
                    if (pendingLines.size > 6) "\n+${pendingLines.size - 6} more" else ""

                val notification = NotificationBuilderWrapper.bigTextStyleBuilder(
                    applicationContext,
                    NotificationBuilderWrapper.CHANNEL_ID_LOANS,
                    title,
                    body
                ).setContentIntent(contentPendingIntent)
                    .setAutoCancel(true)

                notificationManager.notify(NOTIFICATION_SUMMARY_ID, notification.build())
            }

            prefs.edit().putString(KEY_LAST_NOTIFIED_DAY, todayKey).apply()
            Result.success()
        } catch (e: Exception) {
            Timber.e(e, "Error executing LoanDueWorker")
            Result.failure()
        }
    }

    private fun postSingleLoanNotification(
        notificationManager: NotificationManager,
        item: org.totschnig.myexpenses.domain.loan.DueInstallmentInfo
    ) {
        val installment = item.installment
        val loan = item.loan
        val accountLabel = item.accountLabel ?: "Linked Bank Account"
        val formattedAmount = formatRupees(installment.totalAmount)
        val openAppIntent = Intent(applicationContext, LoansActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_SUMMARY_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val payIntent = Intent(applicationContext, LoanNotificationReceiver::class.java).apply {
            action = LoanNotificationReceiver.ACTION_PAY_EMI
            putExtra(LoanNotificationReceiver.EXTRA_INSTALLMENT_ID, installment.id)
            putExtra(LoanNotificationReceiver.EXTRA_NOTIFICATION_ID, NOTIFICATION_SUMMARY_ID)
            putExtra(LoanNotificationReceiver.EXTRA_LOAN_LABEL, loan.label)
            putExtra(LoanNotificationReceiver.EXTRA_AMOUNT, installment.totalAmount)
            putExtra(LoanNotificationReceiver.EXTRA_ACCOUNT_LABEL, accountLabel)
        }
        val payPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            NOTIFICATION_SUMMARY_ID,
            payIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationBuilderWrapper.bigTextStyleBuilder(
            applicationContext,
            NotificationBuilderWrapper.CHANNEL_ID_LOANS,
            "${applicationContext.getString(R.string.emi_due_today)}: ${loan.label}",
            "EMI #${installment.installmentNumber} of $formattedAmount is due from $accountLabel."
        ).setContentIntent(contentPendingIntent)
            .addAction(0, applicationContext.getString(R.string.pay_now), payPendingIntent)
            .setAutoCancel(true)

        notificationManager.notify(NOTIFICATION_SUMMARY_ID, notification.build())
    }

    private fun postSingleCommitmentNotification(
        notificationManager: NotificationManager,
        item: org.totschnig.myexpenses.domain.commitment.DueCommitmentInfo
    ) {
        val commitment = item.commitment
        val accountLabel = item.accountLabel ?: "Linked Account"
        val formattedAmount = if (item.amount > 0L) formatRupees(item.amount) else "Variable amount"
        val openAppIntent = Intent(applicationContext, LoansActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_SUMMARY_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val payIntent = Intent(applicationContext, LoanNotificationReceiver::class.java).apply {
            action = LoanNotificationReceiver.ACTION_PAY_COMMITMENT
            putExtra(LoanNotificationReceiver.EXTRA_PAYMENT_ID, commitment.id)
            putExtra(LoanNotificationReceiver.EXTRA_NOTIFICATION_ID, NOTIFICATION_SUMMARY_ID)
            putExtra(LoanNotificationReceiver.EXTRA_LOAN_LABEL, commitment.name)
            putExtra(LoanNotificationReceiver.EXTRA_AMOUNT, item.amount)
            putExtra(LoanNotificationReceiver.EXTRA_ACCOUNT_LABEL, accountLabel)
        }
        val payPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            NOTIFICATION_SUMMARY_ID,
            payIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationBuilderWrapper.bigTextStyleBuilder(
            applicationContext,
            NotificationBuilderWrapper.CHANNEL_ID_LOANS,
            "Payment Due: ${commitment.name}",
            "$formattedAmount is due from $accountLabel."
        ).setContentIntent(contentPendingIntent)
            .addAction(0, applicationContext.getString(R.string.pay_now), payPendingIntent)
            .setAutoCancel(true)

        notificationManager.notify(NOTIFICATION_SUMMARY_ID, notification.build())
    }

    private fun formatRupees(minorUnits: Long): String = formatCommitmentAmount(minorUnits)

    companion object {
        private const val WORK_NAME = "LoanDueWorker"
        private const val PREFS_NAME = "loan_due_notifications"
        private const val KEY_LAST_NOTIFIED_DAY = "last_notified_day"
        private const val NOTIFICATION_SUMMARY_ID = 80001
        private const val MAX_OVERDUE_NOTIFY_DAYS = 7L

        fun enqueue(context: Context) {
            try {
                val workManager = WorkManager.getInstance(context)
                val periodicWork = PeriodicWorkRequestBuilder<LoanDueWorker>(24, TimeUnit.HOURS)
                    .build()
                workManager.enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    periodicWork
                )
            } catch (t: Throwable) {
                Timber.e(t, "WorkManager not available or failed to enqueue LoanDueWorker")
            }
        }
    }
}
