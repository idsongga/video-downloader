package kr.co.mp3converter;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int FILES=73, FOLDER=74;
    private static final int INK=Color.rgb(26,43,40), MUTED=Color.rgb(91,110,104),
        ACCENT=Color.rgb(28,102,91), BG=Color.rgb(244,247,245), BORDER=Color.rgb(219,231,226);
    private final LinkedHashMap<Uri,String> queue=new LinkedHashMap<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Uri folder;
    private Button add, clear, choose, start;
    private TextView selection, destination, phase, summary, rate, resultLog;
    private ProgressBar progress;
    private volatile boolean running;
    private final ArrayDeque<String> recentResults=new ArrayDeque<>();
    private final Object resultLock=new Object();
    private int succeeded, skipped, failed;
    private File engine;
    private ScrollView scroll;
    private LinearLayout root;

    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius));
        if(stroke!=0)d.setStroke(dp(1),stroke);
        return d;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        engine=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg.so");
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(18),dp(18),dp(24));scroll.addView(root);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(18)+safe.left,dp(18)+safe.top,dp(18)+safe.right,dp(24)+safe.bottom);
            return insets;
        });
        setContentView(scroll);
        text(root,"MP3 일괄 변환기",29,INK,true);
        text(root,"192 kbps  ·  기기 내부에서 변환",14,MUTED,false);
        LinearLayout files=card();
        text(files,"변환할 파일",19,INK,true);
        selection=text(files,"선택된 파일 없음",14,MUTED,false);
        add=button(files,"파일 추가",true);add.setOnClickListener(v->pickFiles());
        clear=button(files,"선택 목록 비우기",false);clear.setOnClickListener(v->{queue.clear();refresh();});
        LinearLayout target=card();
        text(target,"출력 설정",19,INK,true);
        rate=text(target,"MP3 / 192 kbps (고정)",16,ACCENT,true);
        destination=text(target,"저장 폴더를 지정하세요.",14,MUTED,false);
        choose=button(target,"저장 폴더 선택",false);choose.setOnClickListener(v->pickFolder());
        text(target,"원본은 보존됩니다. 같은 파일명이 있으면 건너뜁니다.",12,MUTED,false);
        LinearLayout status=card();
        start=button(status,"MP3 변환 시작",true);start.setOnClickListener(v->begin());
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);status.addView(progress,new LinearLayout.LayoutParams(-1,dp(16)));
        phase=text(status,"변환 대기 중",15,INK,true);
        summary=text(status,"성공 0 · 건너뜀 0 · 실패 0",14,MUTED,false);
        resultLog=text(status,"",13,MUTED,false);
        Button licenses=button(root,"오픈소스 및 이용 안내",false);
        licenses.setOnClickListener(v->showLicenses());
        refresh();
        if(!engine.isFile()||!engine.canExecute()){
            phase.setText("변환 엔진을 찾을 수 없습니다. APK를 다시 확인하세요.");
            start.setEnabled(false);
        }
    }
    private TextView text(LinearLayout container,String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);
        t.setPadding(0,dp(4),0,dp(5));
        container.addView(t,new LinearLayout.LayoutParams(-1,-2));return t;
    }
    private LinearLayout card(){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(15),dp(13),dp(15),dp(13));c.setBackground(bg(Color.WHITE,16,BORDER));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(12);root.addView(c,p);return c;
    }
    private Button button(LinearLayout container,String label,boolean primary){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(16);
        b.setTextColor(primary?Color.WHITE:INK);b.setBackground(bg(primary?ACCENT:Color.WHITE,12,primary?0:BORDER));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(51));p.topMargin=dp(9);container.addView(b,p);
        return b;
    }
    private void pickFiles(){
        if(running)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,FILES);
    }
    private void pickFolder(){
        if(running)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,FOLDER);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||running)return;
        if(request==FILES){
            ClipData clip=data.getClipData();
            if(clip!=null){for(int n=0;n<clip.getItemCount();n++)addUri(clip.getItemAt(n).getUri());}
            else if(data.getData()!=null)addUri(data.getData());
        }else if(request==FOLDER){
            folder=data.getData();
            if(folder!=null){
                try{getContentResolver().takePersistableUriPermission(folder,data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION));}catch(SecurityException ignored){}
            }
        }
        refresh();
    }
    private void addUri(Uri uri){
        if(uri==null||queue.containsKey(uri))return;
        // Temporary read permission is enough for current-session conversion. No hundreds-of-grants ceiling.
        queue.put(uri,displayName(uri));
    }
    private String displayName(Uri uri){
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);
        }catch(Exception ignored){}
        return "이름을 확인할 수 없는 파일";
    }
    private void refresh(){
        StringBuilder s=new StringBuilder(queue.size()+"개 선택");
        int n=0;for(String name:queue.values()){if(n++==4){s.append("\n외 ").append(queue.size()-4).append("개");break;}s.append("\n").append(name);}
        selection.setText(s.toString());
        destination.setText(folder==null?"저장 폴더를 지정하세요.":DocumentsContract.getTreeDocumentId(folder));
        add.setEnabled(!running);clear.setEnabled(!running&&!queue.isEmpty());choose.setEnabled(!running);
        start.setEnabled(!running&&!queue.isEmpty()&&folder!=null&&engine.isFile()&&engine.canExecute());
        start.setAlpha(start.isEnabled()?1f:.5f);
    }
    private void begin(){
        if(running||queue.isEmpty()||folder==null)return;
        final ArrayList<Map.Entry<Uri,String>> files=new ArrayList<>(queue.entrySet());
        final Uri outputFolder=folder;
        running=true;succeeded=skipped=failed=0;recentResults.clear();resultLog.setText("");progress.setProgress(0);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refresh();phase.setText("변환 준비 중");
        worker.execute(()->{
            for(int i=0;i<files.size();i++){
                Map.Entry<Uri,String> item=files.get(i);
                String status;int kind;
                try{status=convert(item.getKey(),item.getValue(),outputFolder,i,files.size());kind=status.startsWith("건너뜀")?1:0;}
                catch(Exception e){status="실패: "+safeMessage(e);kind=2;}
                synchronized(resultLock){
                    if(kind==0)succeeded++;else if(kind==1)skipped++;else failed++;
                    recentResults.addLast(item.getValue()+" — "+status);
                    // Limit only the on-screen log, not selection, conversion, or output files.
                    while(recentResults.size()>40)recentResults.removeFirst();
                }
                final int completed=i+1;
                runOnUiThread(()->updateResults(completed,files.size()));
            }
            runOnUiThread(()->{
                running=false;progress.setProgress(1000);phase.setText("전체 작업 종료");
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);refresh();
            });
        });
    }
    private String safeMessage(Exception e){String m=e.getMessage();return m==null?e.getClass().getSimpleName():m;}
    private void updateResults(int done,int total){
        progress.setProgress((int)((long)done*1000/total));
        synchronized(resultLock){
            summary.setText(done+"/"+total+"개 · 성공 "+succeeded+" · 건너뜀 "+skipped+" · 실패 "+failed);
            resultLog.setText(android.text.TextUtils.join("\n",recentResults));
        }
    }
    private void report(int index,int total,String name,int pct,String stage){
        runOnUiThread(()->{
            phase.setText(stage+" · "+name+" ("+(index+1)+"/"+total+")"+(pct>=0?" "+pct+"%":""));
            progress.setProgress((int)(((long)index*1000+(pct<0?0:pct*10L))/total));
        });
    }
    private static String mp3Name(String name)throws IOException{
        if(name.isEmpty()||name.equals(".")||name.equals("..")||name.contains("/")||name.contains("\\"))
            throw new IOException("안전하지 않은 파일명");
        int dot=name.lastIndexOf('.');
        return (dot>0?name.substring(0,dot):name)+".mp3";
    }
    private Uri parentDocument(Uri tree){
        return DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
    }
    private boolean exists(Uri tree,String name)throws IOException{
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        try(Cursor c=getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null)throw new IOException("저장 폴더를 확인할 수 없습니다.");
            while(c.moveToNext())if(name.equalsIgnoreCase(c.getString(0)))return true;
            return false;
        }catch(Exception e){throw new IOException("저장 폴더 확인 실패: "+safeMessage(e),e);}
    }
    private static void copy(InputStream in,OutputStream out)throws IOException{
        if(in==null||out==null)throw new IOException("파일을 열 수 없습니다.");
        byte[] b=new byte[256*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);
    }
    private long duration(File source){
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{r.setDataSource(source.getAbsolutePath());return Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION))*1000L;}
        catch(Exception ignored){return 0;}
        finally{try{r.release();}catch(Exception ignored){}}
    }
    private String convert(Uri uri,String name,Uri tree,int index,int total)throws Exception{
        String result=mp3Name(name);
        if(exists(tree,result))return "건너뜀: 동일 파일명 존재";
        File source=null,temp=null;
        Uri created=null;boolean saved=false;
        try{
            report(index,total,name,-1,"읽는 중");
            source=File.createTempFile("input-",".media",getCacheDir());
            temp=File.createTempFile("output-",".mp3",getCacheDir());
            try(InputStream input=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(source)){copy(input,out);}
            long length=duration(source);
            List<String> cmd=Arrays.asList(engine.getAbsolutePath(),"-hide_banner","-loglevel","error","-nostdin","-y",
                "-protocol_whitelist","file,pipe","-i",source.getAbsolutePath(),"-map","0:a:0","-vn","-sn","-dn",
                "-map_metadata","0","-c:a","libmp3lame","-b:a","192k","-ar","44100","-ac","2","-progress","pipe:1","-nostats",temp.getAbsolutePath());
            Process p=new ProcessBuilder(cmd).redirectErrorStream(true).start();
            String lastError="";int last=-1;
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(p.getInputStream(),java.nio.charset.StandardCharsets.UTF_8))){
                report(index,total,name,0,"변환 중");
                String line;while((line=reader.readLine())!=null){
                    if(line.startsWith("out_time_us=")&&length>0){
                        try{int pct=(int)Math.max(0,Math.min(99,Long.parseLong(line.substring(12))*100.0/length));
                            if(pct!=last){last=pct;report(index,total,name,pct,"변환 중");}}catch(NumberFormatException ignored){}
                    }else if(!line.contains("="))lastError=line.length()>250?line.substring(0,250):line;
                }
            }
            if(p.waitFor()!=0||temp.length()==0)throw new IOException("오디오 변환 불가"+(lastError.isEmpty()?"":": "+lastError));
            if(exists(tree,result))return "건너뜀: 동일 파일명 존재";
            report(index,total,name,99,"저장 중");
            created=DocumentsContract.createDocument(getContentResolver(),parentDocument(tree),"audio/mpeg",result);
            if(created==null)throw new IOException("저장 파일 생성 실패");
            if(!result.equals(displayName(created)))return "건너뜀: 저장소가 원본 파일명을 변경함";
            if(created.equals(uri))throw new IOException("원본 덮어쓰기 방지");
            try(InputStream in=new FileInputStream(temp);OutputStream out=getContentResolver().openOutputStream(created,"w")){copy(in,out);}
            saved=true;return "성공: "+result;
        }finally{
            if(created!=null&&!saved&&!created.equals(uri))try{DocumentsContract.deleteDocument(getContentResolver(),created);}catch(Exception ignored){}
            if(source!=null)source.delete();if(temp!=null)temp.delete();
        }
    }
    private void showLicenses(){
        new AlertDialog.Builder(this).setTitle("오픈소스·이용 안내")
          .setMessage("FFmpeg 및 LAME (LGPL). 소스와 빌드 스크립트는 아래 프로젝트에서 확인할 수 있습니다.\n\nhttps://github.com/idsongga/video-downloader/tree/mp3-converter-android/android-native\n\n파일은 외부로 전송되지 않습니다. 합법적으로 소유하거나 변환 권한이 있는 파일만 변환하세요. 작업 동안 앱을 열어 두세요. 지원되지 않는 코덱·DRM 파일은 변환할 수 없습니다.")
          .setPositiveButton("닫기",null).show();
    }
    @Override public void onBackPressed(){
        if(running){new AlertDialog.Builder(this).setMessage("변환 중입니다. 앱을 열어 둔 상태에서 완료될 때까지 기다려 주세요.").setPositiveButton("확인",null).show();}
        else super.onBackPressed();
    }
}
