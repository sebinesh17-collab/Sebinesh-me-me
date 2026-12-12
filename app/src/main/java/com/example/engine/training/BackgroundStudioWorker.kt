package com.example.engine.training

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.database.NeuralStudioDatabase
import com.example.core.database.StudioRepository
import com.example.core.database.TrainingJobEntity
import com.example.engine.dataset.DatasetProcessor

class BackgroundStudioWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskType = inputData.getString(KEY_TASK_TYPE) ?: "TRAINING"
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        setForeground(createForegroundInfo("Neural AI Studio: $taskType"))

        val repo = StudioRepository(applicationContext)
        val db = NeuralStudioDatabase.getInstance(applicationContext)
        val job = db.trainingDao().getJobById(jobId) ?: return Result.failure()

        val files = repo.getDatasetFilesOnce(job.datasetId)
        val samples = DatasetProcessor.extractNumericSamplesFromDataset(applicationContext, files)
        val trainer = OnDeviceNeuralTrainer(applicationContext, repo)
        val res = trainer.trainOnDeviceMlp(
            job = job,
            samples = samples.first,
            classLabels = samples.second
        )
        return if (res.isSuccess) Result.success() else Result.failure()
    }

    private fun createForegroundInfo(title: String): ForegroundInfo {
        val channelId = "neural_studio_bg_channel"
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "Background AI Jobs", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setContentTitle(title)
            .setContentText("Running neural computation task...")
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(1042, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(1042, notif)
        }
    }

    companion object {
        const val KEY_TASK_TYPE = "task_type"
        const val KEY_JOB_ID = "job_id"

        fun enqueueTraining(context: Context, jobId: String) {
            val req = OneTimeWorkRequestBuilder<BackgroundStudioWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(KEY_TASK_TYPE, "On-Device Training")
                        .putString(KEY_JOB_ID, jobId)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
