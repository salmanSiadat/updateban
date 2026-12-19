package ir.robino.releasewatch;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.util.concurrent.TimeUnit;

public class CheckJob extends JobService {
    private Thread active;
    static boolean schedule(Context c){
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(js.getPendingJob(97)!=null)return true;
        JobInfo j=new JobInfo.Builder(97,new ComponentName(c,CheckJob.class))
           .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
           .setPersisted(true).setPeriodic(TimeUnit.HOURS.toMillis(12)).build();
        return js.schedule(j)==JobScheduler.RESULT_SUCCESS;
    }
    @Override public boolean onStartJob(JobParameters args){
        Thread t=new Thread(()->{
            try{new Engine(this).check();}
            catch(RuntimeException e){android.util.Log.w("UpdateWatch","Background check failed",e);}
            finally{
                Thread self=Thread.currentThread();
                new Handler(Looper.getMainLooper()).post(()->{
                    if(active==self){active=null;jobFinished(args,false);}
                });
            }
        },"release-periodic");
        active=t;t.start();return true;
    }
    @Override public boolean onStopJob(JobParameters args){
        if(active!=null)active.interrupt();
        active=null;return false;
    }
}

