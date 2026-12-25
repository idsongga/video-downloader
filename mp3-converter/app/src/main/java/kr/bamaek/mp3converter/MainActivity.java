package kr.bamaek.mp3converter;

import android.app.Activity;
import android.os.Bundle;
import android.os.Environment;
import android.os.SystemClock;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.util.Locale;

public class MainActivity extends Activity {
    private final int BG=Color.rgb(15,23,42), CARD=Color.rgb(30,41,59), TEXT=Color.rgb(241,245,249),
        MUTED=Color.rgb(177,192,211), GREEN=Color.rgb(52,211,153);
    private Uri source, result;
    private String sourceName="선택된 파일 없음", resultName="";
    private TextView fileText, status, resultText, percent;
    private Button pick, convert, cancel, play, share;
    private RadioGroup quality;
    private ProgressBar progress;
    private volatile boolean stop=false, running=false;
    private boolean libraryReady;
    private static native long nativeInit(int rate,int channels,int kbps);
    private static native int nativeEncode(long p,short[] pcm,int frames,int channels,byte[] mp3);
    private static native int nativeFlush(long p,byte[] mp3);
    private static native void nativeClose(long p);

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try { System.loadLibrary("mp3lame"); System.loadLibrary("mp3bridge"); libraryReady=true; }
        catch (UnsatisfiedLinkError e) { libraryReady=false; }
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22),dp(26),dp(22),dp(24)); scroll.addView(root);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            root.setPadding(dp(22)+insets.getSystemWindowInsetLeft(),dp(26)+insets.getSystemWindowInsetTop(),
                dp(22)+insets.getSystemWindowInsetRight(),dp(24)+insets.getSystemWindowInsetBottom()); return insets;
        });
        addText(root,"동영상 → MP3",30,TEXT,true);
        addText(root,"동영상의 소리만 추출하여 MP3로 저장합니다.",15,MUTED,false);
        gap(root,24);
        LinearLayout input=panel(root);
        addText(input,"동영상 파일",17,TEXT,true);
        fileText=addText(input,sourceName,15,MUTED,false); fileText.setMaxLines(3);
        gap(input,10);
        pick=button(input,"동영상 선택",false); pick.setOnClickListener(v->choose());
        gap(root,14);
        LinearLayout settings=panel(root);
        addText(settings,"MP3 음질",17,TEXT,true);
        quality=new RadioGroup(this); quality.setOrientation(RadioGroup.HORIZONTAL);
        int[] rates={128,192,320};
        for(int rate:rates){
            RadioButton option=new RadioButton(this); option.setId(rate); option.setText(rate+" kbps");
            option.setTextSize(13); option.setTextColor(TEXT);
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
            quality.addView(option,new RadioGroup.LayoutParams(0,dp(48),1));
        }
        quality.check(192); settings.addView(quality);
        addText(settings,"192 kbps 권장 · 높은 음질은 파일 용량이 증가합니다.",13,MUTED,false);
        gap(root,18);
        convert=button(root,"MP3 변환 시작",true);
        convert.setOnClickListener(v->startConversion());
        gap(root,14);
        LinearLayout progressPanel=panel(root);
        LinearLayout progressHead=new LinearLayout(this); progressHead.setOrientation(LinearLayout.HORIZONTAL);
        status=text("파일을 선택해 주세요.",15,TEXT,true);
        progressHead.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        percent=text("0%",15,GREEN,true); progressHead.addView(percent); progressPanel.addView(progressHead);
        gap(progressPanel,12);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(71,85,105)));
        progress.setMax(100); progressPanel.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
        cancel=button(progressPanel,"변환 취소",false); cancel.setVisibility(View.GONE);
        cancel.setOnClickListener(v->{stop=true;status.setText("취소 중…");cancel.setEnabled(false);});
        gap(root,14);
        LinearLayout output=panel(root);
        addText(output,"저장 폴더",17,TEXT,true);
        addText(output,"내 파일 → 내부 저장공간 → Music → MP3Converter",14,MUTED,false);
        resultText=addText(output,"아직 저장된 MP3가 없습니다.",14,MUTED,false);
        play=button(output,"저장한 MP3 열기",false); play.setOnClickListener(v->openResult());
        share=button(output,"MP3 공유",false); share.setOnClickListener(v->shareResult());
        gap(root,16);
        addText(root,"변환은 기기 내부에서만 진행되며 원본은 변경하지 않습니다. 광고 및 인터넷 권한이 없습니다.",13,MUTED,false);
        if(!libraryReady) status.setText("MP3 엔진을 불러오지 못했습니다.");
        setContentView(scroll); refreshControls();
    }

    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable rounded(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(16));return d;}
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(3),1f);return t;
    }
    private TextView addText(LinearLayout parent,String value,int size,int color,boolean bold){
        TextView t=text(value,size,color,bold);parent.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    private void gap(LinearLayout parent,int size){View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(1,dp(size)));}
    private LinearLayout panel(LinearLayout parent){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(16),dp(15),dp(16),dp(15));
        l.setBackground(rounded(CARD));parent.addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
    }
    private Button button(LinearLayout parent,String value,boolean primary){
        Button b=new Button(this);b.setAllCaps(false);b.setText(value);b.setTextSize(16);
        b.setTextColor(primary?BG:TEXT);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setBackground(rounded(primary?GREEN:Color.rgb(51,65,85)));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(50));p.topMargin=dp(8);parent.addView(b,p);return b;
    }
    private void refreshControls(){
        pick.setEnabled(!running);convert.setEnabled(!running&&source!=null&&libraryReady);
        convert.setAlpha(convert.isEnabled()?1f:.45f);
        for(int i=0;i<quality.getChildCount();i++)quality.getChildAt(i).setEnabled(!running);
        cancel.setVisibility(running?View.VISIBLE:View.GONE);cancel.setEnabled(running&&!stop);
        play.setVisibility(result!=null?View.VISIBLE:View.GONE);share.setVisibility(result!=null?View.VISIBLE:View.GONE);
    }
    private void choose(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("video/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(i,7);}catch(Exception e){status.setText("파일 선택기를 열 수 없습니다.");}
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=7||code!=RESULT_OK||data==null||data.getData()==null)return;
        source=data.getData();sourceName="동영상";
        try(Cursor c=getContentResolver().query(source,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))sourceName=c.getString(0);
        }catch(Exception ignored){}
        fileText.setText(sourceName);status.setText("변환 준비 완료");progress.setProgress(0);percent.setText("0%");refreshControls();
    }
    private void startConversion(){
        if(running||source==null||!libraryReady)return;
        running=true;stop=false;refreshControls();progress.setIndeterminate(false);progress.setProgress(0);percent.setText("0%");
        status.setText("오디오 확인 중…");getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Uri current=source;String name=sourceName;int kbps=quality.getCheckedRadioButtonId();
        new Thread(()->{
            Uri saved=null;String savedName="";String message;boolean success=false;
            File tmp=null;
            try{
                tmp=File.createTempFile("mp3-converter-",".mp3",getCacheDir());
                encode(current,tmp,kbps);
                checkStop();
                publishProgress(99,"MP3 저장 중…");
                savedName=outputName(name,kbps);
                saved=saveFile(tmp,savedName);success=true;message="변환 완료";
            }catch(InterruptedIOException e){message="변환을 취소했습니다.";}
            catch(Throwable e){String why=e.getMessage();message="변환 실패: "+(why==null?e.getClass().getSimpleName():why);}
            finally{if(tmp!=null)tmp.delete();}
            final Uri finalSaved=saved;final String finalName=savedName,finalMessage=message;final boolean ok=success;
            runOnUiThread(()->{
                running=false;progress.setIndeterminate(false);status.setText(finalMessage);
                if(ok){progress.setProgress(100);percent.setText("100%");result=finalSaved;resultName=finalName;resultText.setText(finalName);}
                else{progress.setProgress(0);percent.setText("0%");}
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);refreshControls();
            });
        },"MP3-Encoding").start();
    }
    private void checkStop()throws InterruptedIOException{if(stop)throw new InterruptedIOException("취소");}
    private void publishProgress(int n,String s){runOnUiThread(()->{
        if(!running||stop)return;
        status.setText(s);
        if(n<0){progress.setIndeterminate(true);percent.setText("진행 중");}
        else{progress.setIndeterminate(false);progress.setProgress(n);percent.setText(n+"%");}
    });}
    private void encode(Uri uri, File out, int kbps)throws Exception{
        MediaExtractor extractor=new MediaExtractor();MediaCodec decoder=null;boolean started=false;long encoder=0;
        int activeRate=0,activeChannels=0,pcmEncoding=AudioFormat.ENCODING_PCM_16BIT;
        long framesWritten=0;
        byte[] mp3=new byte[20000];short[] pcm=new short[8192*2];
        try(BufferedOutputStream output=new BufferedOutputStream(new FileOutputStream(out))){
            extractor.setDataSource(this,uri,null);
            int audio=-1;MediaFormat format=null;String mime=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);String type=f.getString(MediaFormat.KEY_MIME);
                if(type!=null&&type.startsWith("audio/")){audio=i;format=f;mime=type;break;}
            }
            if(audio<0)throw new IOException("오디오 트랙이 없는 파일입니다.");
            long duration=format.containsKey(MediaFormat.KEY_DURATION)?format.getLong(MediaFormat.KEY_DURATION):0;
            extractor.selectTrack(audio);
            format.setInteger(MediaFormat.KEY_PCM_ENCODING,AudioFormat.ENCODING_PCM_16BIT);
            decoder=MediaCodec.createDecoderByType(mime);decoder.configure(format,null,null,0);decoder.start();started=true;
            boolean inputEnd=false,outputEnd=false;MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            long lastUpdate=0,lastActivity=SystemClock.elapsedRealtime();
            while(!outputEnd){
                checkStop();
                if(!inputEnd){
                    int idx=decoder.dequeueInputBuffer(10000);
                    if(idx>=0){
                        ByteBuffer in=decoder.getInputBuffer(idx);if(in==null)throw new IOException("디코더 입력 오류");
                        in.clear();int size=extractor.readSampleData(in,0);
                        if(size<0){decoder.queueInputBuffer(idx,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnd=true;}
                        else{
                            long pts=extractor.getSampleTime();
                            decoder.queueInputBuffer(idx,0,size,Math.max(0,pts),0);extractor.advance();
                        }
                        lastActivity=SystemClock.elapsedRealtime();
                    }
                }
                int index=decoder.dequeueOutputBuffer(info,10000);
                if(index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                    MediaFormat f=decoder.getOutputFormat();
                    pcmEncoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                    if(encoder!=0&&(activeRate!=f.getInteger(MediaFormat.KEY_SAMPLE_RATE)||activeChannels!=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)))
                        throw new IOException("변환 중 오디오 형식이 변경되었습니다.");
                    lastActivity=SystemClock.elapsedRealtime();
                }else if(index>=0){
                    try{
                        if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                            if(encoder==0){
                                MediaFormat f=decoder.getOutputFormat();
                                activeRate=f.getInteger(MediaFormat.KEY_SAMPLE_RATE);activeChannels=f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                                pcmEncoding=f.containsKey(MediaFormat.KEY_PCM_ENCODING)?f.getInteger(MediaFormat.KEY_PCM_ENCODING):AudioFormat.ENCODING_PCM_16BIT;
                                if(activeChannels<1||activeChannels>2)throw new IOException("모노/스테레오 오디오만 지원합니다.");
                                if(pcmEncoding!=AudioFormat.ENCODING_PCM_16BIT&&pcmEncoding!=AudioFormat.ENCODING_PCM_FLOAT)
                                    throw new IOException("지원되지 않는 PCM 형식입니다.");
                                encoder=nativeInit(activeRate,activeChannels,kbps);if(encoder==0)throw new IOException("MP3 인코더 초기화 실패");
                            }
                            ByteBuffer b=decoder.getOutputBuffer(index);
                            if(b==null)throw new IOException("디코더 출력 오류");
                            b.position(info.offset);b.limit(info.offset+info.size);b.order(ByteOrder.LITTLE_ENDIAN);
                            int bytesPerSample=pcmEncoding==AudioFormat.ENCODING_PCM_FLOAT?4:2;
                            int bytesPerFrame=activeChannels*bytesPerSample;
                            if(b.remaining()%bytesPerFrame!=0)throw new IOException("오디오 데이터 정렬 오류");
                            while(b.remaining()>=bytesPerFrame){
                                checkStop();int frames=Math.min(8192,b.remaining()/bytesPerFrame);
                                for(int i=0;i<frames*activeChannels;i++){
                                    if(bytesPerSample==2)pcm[i]=b.getShort();
                                    else {float s=b.getFloat();pcm[i]=(short)Math.round(Math.max(-1f,Math.min(1f,s))*32767f);}
                                }
                                int bytes=nativeEncode(encoder,pcm,frames,activeChannels,mp3);
                                if(bytes<0)throw new IOException("MP3 인코딩 오류 ("+bytes+")");
                                output.write(mp3,0,bytes);framesWritten+=frames;
                            }
                            long now=SystemClock.elapsedRealtime();
                            if(now-lastUpdate>200){int n=duration>0?(int)Math.max(0,Math.min(98,100.0*info.presentationTimeUs/duration)):-1;
                                publishProgress(n,"MP3 변환 중…");lastUpdate=now;}
                        }
                        outputEnd=(info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0;
                    }finally{decoder.releaseOutputBuffer(index,false);}
                    lastActivity=SystemClock.elapsedRealtime();
                }
                if(SystemClock.elapsedRealtime()-lastActivity>30000)throw new IOException("오디오 디코딩 응답 시간 초과");
            }
            if(encoder==0||framesWritten==0)throw new IOException("변환할 오디오 데이터가 없습니다.");
            int bytes=nativeFlush(encoder,mp3);if(bytes<0)throw new IOException("MP3 완료 처리 오류");
            output.write(mp3,0,bytes);output.flush();
        }finally{
            if(encoder!=0)nativeClose(encoder);
            if(decoder!=null){if(started)try{decoder.stop();}catch(Exception ignored){}try{decoder.release();}catch(Exception ignored){}}
            extractor.release();
        }
    }
    private String outputName(String filename,int kbps){
        int dot=filename.lastIndexOf('.');String base=dot>0?filename.substring(0,dot):filename;
        base=base.replaceAll("[\\\\/:*?\"<>|]","_").trim();if(base.isEmpty())base="동영상";
        if(base.length()>100)base=base.substring(0,100);
        return base+"_"+kbps+"kbps_"+new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new java.util.Date())+".mp3";
    }
    private Uri saveFile(File file,String name)throws IOException{
        ContentValues values=new ContentValues();values.put(MediaStore.Audio.Media.DISPLAY_NAME,name);
        values.put(MediaStore.Audio.Media.MIME_TYPE,"audio/mpeg");
        values.put(MediaStore.Audio.Media.RELATIVE_PATH,Environment.DIRECTORY_MUSIC+"/MP3Converter");
        values.put(MediaStore.Audio.Media.IS_PENDING,1);
        Uri dest=getContentResolver().insert(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
        if(dest==null)throw new IOException("저장 폴더를 만들 수 없습니다.");
        boolean success=false;
        try{
            try(InputStream in=new FileInputStream(file);OutputStream out=getContentResolver().openOutputStream(dest,"w")){
                if(out==null)throw new IOException("저장 파일을 열 수 없습니다.");
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1){checkStop();out.write(buf,0,n);}
            }
            checkStop();values.clear();values.put(MediaStore.Audio.Media.IS_PENDING,0);
            if(getContentResolver().update(dest,values,null,null)!=1)throw new IOException("파일 저장을 완료할 수 없습니다.");
            success=true;return dest;
        }finally{if(!success)getContentResolver().delete(dest,null,null);}
    }
    private void openResult(){
        if(result==null)return;
        Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(result,"audio/mpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivity(i);}catch(Exception e){Toast.makeText(this,"MP3 재생 앱이 없습니다. 내 파일에서 확인하세요.",Toast.LENGTH_LONG).show();}
    }
    private void shareResult(){
        if(result==null)return;
        Intent i=new Intent(Intent.ACTION_SEND).setType("audio/mpeg").putExtra(Intent.EXTRA_STREAM,result).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivity(Intent.createChooser(i,"MP3 공유"));}catch(Exception e){Toast.makeText(this,"공유할 앱이 없습니다.",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onDestroy(){stop=true;super.onDestroy();}
}
