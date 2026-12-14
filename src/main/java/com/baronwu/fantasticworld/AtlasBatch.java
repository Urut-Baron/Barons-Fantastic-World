package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

/**
 * alpha.53 地图批量查询和离线高度图共用的采样队列。
 * 工作者只读取生成器和固定高度范围，写入各自的结果槽。区块、玩家和网络仍由调用方处理。
 */
final class AtlasBatch implements AutoCloseable {
    // 最多四个采样线程，给客户端和世界生成至少留一颗逻辑核。
    private final int lanes=Math.clamp(Runtime.getRuntime().availableProcessors()-1,1,4);
    private final ExecutorService pool=Executors.newFixedThreadPool(lanes,
            Thread.ofPlatform().daemon().name("BFW atlas columns ",0).factory());

    void run(int count,IntConsumer sample) {
        if(lanes==1 || count<lanes) {
            for(int i=0;i<count;i++)sample.accept(i);
            return;
        }
        var work=new ArrayList<Callable<Void>>(lanes);
        // 相邻区段交给同一个线程，复用列缓存。等所有工作完成后调用方才会读取结果。
        for(int lane=0;lane<lanes;lane++) {
            int start=count*lane/lanes,end=count*(lane+1)/lanes;
            work.add(()->{
                for(int i=start;i<end;i++) {
                    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                    sample.accept(i);
                }
                return null;
            });
        }
        try {
            for(var task:pool.invokeAll(work))task.get();
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Atlas stopped");
        } catch(ExecutionException e) {
            throw new CompletionException(e.getCause());
        }
    }
    @Override public void close() {pool.shutdownNow();}
}
