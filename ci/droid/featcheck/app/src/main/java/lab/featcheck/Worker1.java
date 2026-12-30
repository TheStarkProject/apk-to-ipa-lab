package lab.featcheck;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

public class Worker1 extends Worker {
    public Worker1(@NonNull Context c, @NonNull WorkerParameters p) { super(c, p); }
    @NonNull @Override public Result doWork() { MainActivity.report("work", true, "WorkManager ran the worker"); return Result.success(); }
}
