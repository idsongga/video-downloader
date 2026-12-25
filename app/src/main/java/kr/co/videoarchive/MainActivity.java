package kr.co.videoarchive;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.Locale;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

public class MainActivity extends Activity {
    static final int BG=0xfff4f6f4, INK=0xff18352f, MUTED=0xff526761, ACCENT=0xff17665c, WHITE=0xffffffff;
    static final String DIR="Download/내 영상 보관함/";
    static final Uri COLLECTION=MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    static final String[] QUALITIES={"원본 화질","360p","480p","720p (HD)","1080p (FHD)","1440p (QHD)","2160p (4K)"};
    static final int[] PIXELS={0,360,480,720,1080,1440,2160};
    static final int PICK=701;
    LinearLayout root,body,form,list,qualityRow; EditText url,title;
    Spinner format,quality; CheckBox permission; TextView status,summary;
    ProgressBar progress; Button save,importFile,cancel,homeTab,listTab;
    volatile boolean busy=false, cancelled=false;
    final ExecutorService executor=Executors.newSingleThreadExecutor();

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        root.setPadding(dp(20),dp(16),dp(20),dp(12));
        root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(dp(20)+in.left,dp(12)+in.top,dp(20)+in.right,dp(12)+in.bottom);
            return i;
        });
        setContentView(root);
        TextView brand=text("내 영상 보관함",28,INK,true); root.addView(brand);
        TextView sub=text("내 파일을 안전하게, 내 휴대전화에.",14,MUTED,false); root.addView(sub);
        LinearLayout tabs=new LinearLayout(this); tabs.setPadding(0,dp(18),0,dp(14));
        homeTab=button("파일 저장",true); listTab=button("보관함",false);
        tabs.addView(homeTab,new LinearLayout.LayoutParams(0,dp(48),1)); space(tabs,8,true);
        tabs.addView(listTab,new LinearLayout.LayoutParams(0,dp(48),1)); root.addView(tabs);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); scroll.addView(body);
        buildForm(); buildList();
        homeTab.setOnClickListener(v->show(false)); listTab.setOnClickListener(v->show(true));
        receive(getIntent()); show(false);
    }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);receive(i);show(false);}
    void receive(Intent i){
        if(i!=null && Intent.ACTION_SEND.equals(i.getAction()) && !busy){
            String s=i.getStringExtra(Intent.EXTRA_TEXT); if(s!=null) url.setText(s.trim());
        }
    }
    int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
    TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    GradientDrawable outline(){GradientDrawable d=bg(WHITE,14);d.setStroke(dp(1),0xffd6dfda);return d;}
    Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setTextSize(15);b.setAllCaps(false);b.setMinHeight(dp(44));b.setPadding(dp(12),dp(7),dp(12),dp(7));style(b,primary);return b;}
    void style(Button b,boolean p){b.setBackground(bg(p?ACCENT:0xffe4ece8,14));b.setTextColor(p?WHITE:INK);}
    void space(LinearLayout box,int n,boolean horizontal){View v=new View(this);box.addView(v,new LinearLayout.LayoutParams(horizontal?dp(n):1,horizontal?1:dp(n)));}
    LinearLayout panel(){LinearLayout x=new LinearLayout(this);x.setOrientation(LinearLayout.VERTICAL);x.setPadding(dp(16),dp(16),dp(16),dp(16));x.setBackground(outline());return x;}
    void label(LinearLayout p,String s){p.addView(text(s,15,INK,true));space(p,7,false);}
    EditText input(String hint,int type){EditText e=new EditText(this);e.setSingleLine(true);e.setTextColor(INK);e.setHintTextColor(MUTED);e.setTextSize(15);e.setHint(hint);e.setInputType(type);e.setBackground(outline());e.setPadding(dp(12),dp(14),dp(12),dp(14));return e;}
    Spinner spinner(String[] values){Spinner s=new Spinner(this);ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);s.setBackground(outline());s.setPadding(dp(12),0,dp(12),0);return s;}
    void buildForm(){
        form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);body.addView(form);
        LinearLayout card=panel();form.addView(card);
        label(card,"직접 다운로드 주소");
        url=input("https://…/파일.mp4",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);card.addView(url);
        space(card,8,false);Button paste=button("주소 붙여넣기",false);card.addView(paste);
        paste.setOnClickListener(v->{ClipboardManager c=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(c.hasPrimaryClip()&&c.getPrimaryClip().getItemCount()>0)url.setText(c.getPrimaryClip().getItemAt(0).coerceToText(this));});
        space(card,6,false);card.addView(text("유튜브 시청 주소가 아닌 파일 자체의 HTTPS 주소를 입력하세요.",13,MUTED,false));
        space(card,16,false);label(card,"파일 이름 (선택 사항)");title=input("예: 여행 영상",InputType.TYPE_CLASS_TEXT);card.addView(title);
        space(card,16,false);label(card,"저장 형식");format=spinner(new String[]{"MP4 · 동영상","MP3 · 음원"});card.addView(format,new LinearLayout.LayoutParams(-1,dp(52)));
        qualityRow=new LinearLayout(this);qualityRow.setOrientation(LinearLayout.VERTICAL);card.addView(qualityRow);space(qualityRow,16,false);label(qualityRow,"영상 화질");quality=spinner(QUALITIES);qualityRow.addView(quality,new LinearLayout.LayoutParams(-1,dp(52)));space(qualityRow,5,false);
        qualityRow.addView(text("선택 화질에 해당하는 원본 파일 주소를 사용합니다. 변환·업스케일 없이 실제 해상도를 확인합니다.",13,MUTED,false));
        format.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?> p,View v,int pos,long id){qualityRow.setVisibility(pos==0?View.VISIBLE:View.GONE);}public void onNothingSelected(AdapterView<?> p){}});
        space(card,16,false);permission=new CheckBox(this);permission.setText("본인 소유 또는 다운로드 권한이 있는 파일입니다.");permission.setTextColor(INK);permission.setTextSize(14);card.addView(permission);
        space(card,10,false);save=button("다운로드 및 저장",true);card.addView(save,new LinearLayout.LayoutParams(-1,dp(54)));save.setOnClickListener(v->startDownload());
        space(card,8,false);importFile=button("휴대전화 파일 가져오기",false);card.addView(importFile,new LinearLayout.LayoutParams(-1,dp(50)));
        importFile.setOnClickListener(v->pick());
        space(form,12,false);LinearLayout state=panel();form.addView(state);
        status=text("저장 준비 완료",15,INK,true);state.addView(status);space(state,8,false);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setVisibility(View.GONE);state.addView(progress,new LinearLayout.LayoutParams(-1,dp(8)));
        cancel=button("작업 취소",false);cancel.setVisibility(View.GONE);state.addView(cancel);cancel.setOnClickListener(v->{cancelled=true;status.setText("취소 중…");});
        space(form,12,false);form.addView(text("저장 위치  ·  내 파일 > 다운로드 > 내 영상 보관함",13,MUTED,false));
    }
    void buildList(){list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);body.addView(list);}
    void show(boolean library){form.setVisibility(library?View.GONE:View.VISIBLE);list.setVisibility(library?View.VISIBLE:View.GONE);style(homeTab,!library);style(listTab,library);if(library)refresh();}
    void refresh(){
        list.removeAllViews();LinearLayout head=panel();list.addView(head);summary=text("저장된 파일",20,INK,true);head.addView(summary);TextView loc=text("다운로드 / 내 영상 보관함",13,MUTED,false);head.addView(loc);space(head,8,false);
        Button refresh=button("목록 새로고침",false);head.addView(refresh);refresh.setOnClickListener(v->refresh());space(list,12,false);
        int count=0;
        String[] cols={"_id","_display_name","_size","mime_type"};
        try(Cursor c=getContentResolver().query(COLLECTION,cols,"relative_path=? AND is_pending=0",new String[]{DIR},"date_added DESC")){
            if(c!=null)while(c.moveToNext()){
                count++;Uri u=ContentUris.withAppendedId(COLLECTION,c.getLong(0));String name=c.getString(1),mime=c.getString(3);long bytes=c.getLong(2);
                LinearLayout item=panel();list.addView(item);item.addView(text(name,17,INK,true));space(item,5,false);item.addView(text((mime!=null&&mime.startsWith("audio")?"MP3 음원":"MP4 영상")+"  ·  "+size(bytes),13,MUTED,false));
                space(item,10,false);LinearLayout actions=new LinearLayout(this);item.addView(actions);
                Button play=button("재생",true),share=button("공유",false),del=button("삭제",false);
                for(Button b:new Button[]{play,share,del}){actions.addView(b,new LinearLayout.LayoutParams(0,dp(44),1));if(b!=del)space(actions,6,true);}
                play.setOnClickListener(v->{Intent in=new Intent(this,PlayerActivity.class);in.setData(u);in.putExtra("name",name);in.putExtra("mime",mime);startActivity(in);});
                share.setOnClickListener(v->{Intent send=new Intent(Intent.ACTION_SEND);send.setType(mime==null?"application/octet-stream":mime);send.putExtra(Intent.EXTRA_STREAM,u);send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);send.setClipData(ClipData.newRawUri(name,u));startActivity(Intent.createChooser(send,"파일 공유"));});
                del.setOnClickListener(v->new AlertDialog.Builder(this).setTitle("파일 삭제").setMessage(name+" 파일을 휴대전화에서 삭제할까요?").setNegativeButton("취소",null).setPositiveButton("삭제",(d,w)->{try{getContentResolver().delete(u,null,null);refresh();}catch(Exception e){toast("삭제 실패: "+e.getMessage());}}).show());space(list,10,false);
            }
            summary.setText("저장된 파일 "+count+"개");if(count==0)list.addView(text("아직 저장된 파일이 없습니다.",15,MUTED,false));
        }catch(Exception e){list.addView(text("목록을 열 수 없습니다: "+e.getMessage(),14,MUTED,false));}
    }
    static String size(long n){if(n<0)return "크기 미확인"; return n>=1024*1024?String.format(Locale.KOREA,"%.1f MB",n/1048576.0):String.format(Locale.KOREA,"%.1f KB",n/1024.0);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    boolean allowed(){if(busy)return false;if(!permission.isChecked()){toast("저장 권한 확인 항목을 선택해 주세요.");return false;}return true;}
    String ext(){return format.getSelectedItemPosition()==0?".mp4":".mp3";}
    int expected(){return format.getSelectedItemPosition()==0?PIXELS[quality.getSelectedItemPosition()]:0;}
    static boolean supported(URL u){if(!"https".equalsIgnoreCase(u.getProtocol())||u.getHost().isEmpty()||u.getUserInfo()!=null)return false;String h=u.getHost().toLowerCase(Locale.ROOT);return !(h.equals("youtu.be")||h.endsWith(".youtu.be")||h.equals("youtube.com")||h.endsWith(".youtube.com")||h.equals("googlevideo.com")||h.endsWith(".googlevideo.com")||h.equals("youtube-nocookie.com")||h.endsWith(".youtube-nocookie.com"));}
    void startDownload(){
        if(!allowed())return;
        String x=url.getText().toString().trim();URL u;try{u=new URL(x);if(!supported(u))throw new Exception();}catch(Exception e){toast("권한이 있는 파일의 HTTPS 직링크를 입력하세요. 유튜브 시청 주소는 지원하지 않습니다.");return;}
        final String ex=ext();final int px=expected();final String name=filename(title.getText().toString(),Uri.parse(x).getLastPathSegment(),ex);
        startJob(()->{
            URL target=u;HttpsURLConnection conn=null;
            try{
                for(int i=0;i<=5;i++){
                    checkCancel();if(!supported(target))throw new IOException("지원하지 않는 주소입니다.");
                    conn=(HttpsURLConnection)target.openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(15000);conn.setReadTimeout(15000);
                    int code=conn.getResponseCode();
                    if(code>=300&&code<400){String loc=conn.getHeaderField("Location");conn.disconnect();conn=null;if(loc==null||i==5)throw new IOException("리디렉션 오류");target=new URL(target,loc);continue;}
                    if(code!=200)throw new IOException("서버 응답 HTTP "+code);
                    String content=conn.getContentType();if(content!=null&&(content.toLowerCase(Locale.ROOT).contains("text/")||content.toLowerCase(Locale.ROOT).contains("json")))throw new IOException("파일 주소가 아니라 웹페이지입니다.");
                    try(InputStream in=conn.getInputStream()){return store(in,conn.getContentLengthLong(),name,ex,px);}
                }
                throw new IOException("주소 연결 실패");
            }finally{if(conn!=null)conn.disconnect();}
        });
    }
    void pick(){if(!allowed())return;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"video/mp4","audio/mpeg","audio/mp3"});startActivityForResult(i,PICK);}
    @Override protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);if(r!=PICK||result!=RESULT_OK||data==null||data.getData()==null||!allowed())return;
        Uri u=data.getData();String name=null;long bytes=-1;
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()){name=c.getString(0);if(!c.isNull(1))bytes=c.getLong(1);}}catch(Exception ignored){}
        String type=getContentResolver().getType(u);String lower=name==null?"":name.toLowerCase(Locale.ROOT);
        final String ex=(lower.endsWith(".mp3")||(type!=null&&type.equals("audio/mpeg"))||"audio/mp3".equals(type))?".mp3":".mp4";
        final int px=ex.equals(".mp4")&&format.getSelectedItemPosition()==0?expected():0;final String dest=filename(title.getText().toString(),name,ex);final long length=bytes;
        startJob(()->{try(InputStream in=getContentResolver().openInputStream(u)){if(in==null)throw new IOException("파일을 열 수 없습니다.");return store(in,length,dest,ex,px);}});
    }
    static String filename(String title,String fallback,String ext){
        String name=title.trim();if(name.isEmpty())name=fallback==null?"보관_"+System.currentTimeMillis():fallback;
        name=name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("(?i)\\.(mp4|mp3)$","").trim();
        if(name.isEmpty()||name.equals(".")||name.equals(".."))name="보관_"+System.currentTimeMillis();if(name.length()>100)name=name.substring(0,100);return name+ext;
    }
    interface Job{String run()throws Exception;}
    void startJob(Job job){
        busy=true;cancelled=false;save.setEnabled(false);importFile.setEnabled(false);cancel.setVisibility(View.VISIBLE);progress.setVisibility(View.VISIBLE);progress.setIndeterminate(true);status.setText("파일 확인 중…");getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        executor.execute(()->{String msg;boolean ok=false;try{msg=job.run();ok=true;}catch(Exception e){msg=cancelled?"작업을 취소했습니다.":"저장 실패: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
            final String result=msg;final boolean success=ok;runOnUiThread(()->{busy=false;save.setEnabled(true);importFile.setEnabled(true);cancel.setVisibility(View.GONE);progress.setVisibility(View.GONE);status.setText(result);getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(success){toast(result);if(list.getVisibility()==View.VISIBLE)refresh();}});
        });
    }
    void checkCancel()throws IOException{if(cancelled||Thread.currentThread().isInterrupted())throw new IOException("취소");}
    String store(InputStream in,long total,String name,String ex,int px)throws Exception{
        checkCancel();ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);v.put(MediaStore.MediaColumns.MIME_TYPE,ex.equals(".mp4")?"video/mp4":"audio/mpeg");v.put(MediaStore.MediaColumns.RELATIVE_PATH,DIR);v.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri out=getContentResolver().insert(COLLECTION,v);if(out==null)throw new IOException("저장 위치를 만들 수 없습니다.");boolean success=false;
        try{
            long n=0,last=0;
            try(OutputStream os=getContentResolver().openOutputStream(out,"w")){
                if(os==null)throw new IOException("파일 쓰기 실패");byte[] buf=new byte[65536];int read;
                while((read=in.read(buf))!=-1){checkCancel();os.write(buf,0,read);n+=read;if(SystemClock.elapsedRealtime()-last>250){last=SystemClock.elapsedRealtime();final long done=n;runOnUiThread(()->{status.setText("저장 중 · "+size(done)+(total>0?" / "+size(total):""));progress.setIndeterminate(total<=0);if(total>0)progress.setProgress((int)Math.min(100,(double)done/total*100));});}}
            }
            if(n==0||(total>0&&n!=total))throw new IOException("파일이 비어 있거나 전송이 완료되지 않았습니다.");
            checkCancel();String measured=validate(out,ex,px);checkCancel();ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(getContentResolver().update(out,ready,null,null)!=1)throw new IOException("저장 완료 처리 실패");success=true;
            return "저장 완료 · "+measured+" · "+size(n);
        }finally{if(!success)try{getContentResolver().delete(out,null,null);}catch(Exception ignored){}}
    }
    String validate(Uri uri,String ex,int px)throws Exception{
        MediaMetadataRetriever m=new MediaMetadataRetriever();
        try{
            m.setDataSource(this,uri);
            String mime=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
            String video=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO);
            String audio=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO);
            if(ex.equals(".mp3")){
                if(!"yes".equalsIgnoreCase(audio)||"yes".equalsIgnoreCase(video)||!("audio/mpeg".equalsIgnoreCase(mime)||"audio/mp3".equalsIgnoreCase(mime)))throw new IOException("실제 MP3 파일만 저장 가능합니다. MP4를 MP3로 변환하지 않습니다.");
                return "MP3";
            }
            if(!"yes".equalsIgnoreCase(video)||!"video/mp4".equalsIgnoreCase(mime))throw new IOException("실제 MP4 동영상 파일이 아닙니다.");
            int w=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));int h=Integer.parseInt(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int shorter=Math.min(w,h);if(px>0&&shorter!=px)throw new IOException("요청 "+px+"p와 실제 "+w+"×"+h+" 해상도가 다릅니다. 원본 화질 선택 또는 해당 화질 주소를 사용하세요.");
            return w+"×"+h;
        }catch(IllegalArgumentException e){throw new IOException("파일 형식을 읽을 수 없습니다.",e);}finally{m.release();}
    }
    @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setMessage("작업이 진행 중입니다. 취소하고 나갈까요?").setNegativeButton("계속",null).setPositiveButton("작업 취소",(d,w)->{cancelled=true;show(false);}).show();}else if(list.getVisibility()==View.VISIBLE)show(false);else super.onBackPressed();}
    @Override protected void onDestroy(){cancelled=true;executor.shutdownNow();super.onDestroy();}
}
