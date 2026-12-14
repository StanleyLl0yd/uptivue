package com.sl.uptivue.data.system

import android.app.job.JobParameters
import android.app.job.JobService

class ScheduleProbeService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (params.jobId == ScheduleProbe.JOB_ID) {
            ScheduleProbe.observe(params.extras.getString(ScheduleProbe.TOKEN))
        }
        return false
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
