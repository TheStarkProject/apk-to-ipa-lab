package lab.featcheck;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class Job extends JobService {
    @Override public boolean onStartJob(JobParameters p) { MainActivity.report("job", true, "ran job " + p.getJobId()); return false; }
    @Override public boolean onStopJob(JobParameters p) { return false; }
}
