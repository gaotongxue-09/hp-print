package com.hp.ipp;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** 一次提交后的作业句柄：查询状态、等待结束、取消。 */
public final class PrintJobHandle {

    private final HpPrintTransport transport;
    private final HpPrinter printer;
    private final int jobId;

    private final AtomicReference<JobState> last = new AtomicReference<>();
    private volatile CountDownLatch doneLatch = new CountDownLatch(1);

    private final HpPrintTransport.JobListener listener = new HpPrintTransport.JobListener() {
        @Override
        public void onJobUpdate(int id, JobState state) {
            if (id != jobId) {
                return;
            }
            last.set(state);
            if (state.isDone()) {
                doneLatch.countDown();
            }
        }
    };

    PrintJobHandle(HpPrintTransport transport, HpPrinter printer, int jobId) {
        this.transport = transport;
        this.printer = printer;
        this.jobId = jobId;
        transport.addJobListener(listener);
    }

    public int getJobId() {
        return jobId;
    }

    public HpPrinter getPrinter() {
        return printer;
    }

    /** 最近一次收到的状态（可能为 null，表示还没收到回调）。 */
    public JobState getLastState() {
        return last.get();
    }

    /** 阻塞等待作业结束。返回 true 表示在超时前收到结束回调。 */
    public boolean awaitCompletion(long timeout, TimeUnit unit) throws InterruptedException {
        return doneLatch.await(timeout, unit);
    }

    public boolean isDone() {
        JobState s = last.get();
        return s != null && s.isDone();
    }

    /**
     * 请求取消。取消是异步的：native 会回一个 {@code job-cancelled} 的结束状态，
     * 所以这里<b>不</b>立即 {@link #release()}，方便你继续观察结果；不用了就自己 release()。
     */
    public boolean cancel() {
        return printer.cancel(jobId);
    }

    /** 不再关心该作业的状态回调。 */
    public void release() {
        transport.removeJobListener(listener);
    }

    @Override
    public String toString() {
        return "PrintJobHandle{id=" + jobId + ", last=" + last.get() + '}';
    }
}
