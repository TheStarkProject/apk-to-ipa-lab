package android.print;

public final class PrintJob {
    final PrintJobInfo mInfo;
    PrintJob(PrintJobInfo i) { mInfo = i; }
    public PrintJobId getId() { return mInfo.mId; }
    public PrintJobInfo getInfo() { return mInfo; }
    public void cancel() {}
    public void restart() {}
    public boolean isQueued() { return mInfo.mState == PrintJobInfo.STATE_QUEUED; }
    public boolean isStarted() { return mInfo.mState == PrintJobInfo.STATE_STARTED; }
    public boolean isBlocked() { return false; }
    public boolean isCompleted() { return mInfo.mState == PrintJobInfo.STATE_COMPLETED; }
    public boolean isFailed() { return mInfo.mState == PrintJobInfo.STATE_FAILED; }
    public boolean isCancelled() { return mInfo.mState == PrintJobInfo.STATE_CANCELED; }
}
