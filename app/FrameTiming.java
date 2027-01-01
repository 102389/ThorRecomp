package org.thorrecomp.gba;

/** Small synchronized accumulator; only positive measured durations are counted. */
final class FrameTiming {
    private long gpuTotal, gpuMax, gpuCount, frameTotal, frameMax, frameCount, dropped;
    private static final long MAX_DURATION=60_000_000_000L;
    synchronized void sample(long gpu,long frame,int lost) {
        if(gpu>0&&gpu<=MAX_DURATION){gpuTotal+=gpu;gpuMax=Math.max(gpuMax,gpu);gpuCount++;}
        if(frame>0&&frame<=MAX_DURATION){frameTotal+=frame;frameMax=Math.max(frameMax,frame);frameCount++;}
        if(lost>0)dropped+=lost;
    }
    synchronized String drain() {
        String result="Android window GPU duration "+summary(gpuTotal,gpuMax,gpuCount)
            +"; window total duration "+summary(frameTotal,frameMax,frameCount)
            +"; lost frame-metric callbacks="+dropped;
        gpuTotal=gpuMax=gpuCount=frameTotal=frameMax=frameCount=dropped=0;
        return result;
    }
    private static String summary(long sum,long max,long count) {
        return count==0?"unavailable":"mean us="+(sum/count/1000)+", max us="+(max/1000)+", samples="+count;
    }
}
