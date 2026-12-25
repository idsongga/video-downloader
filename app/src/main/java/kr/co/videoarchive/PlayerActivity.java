package kr.co.videoarchive;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
public class PlayerActivity extends Activity {
    VideoView player; int position;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff102b26);
        root.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);return i;});
        Button back=new Button(this);back.setText("보관함으로 돌아가기");back.setOnClickListener(v->finish());root.addView(back);
        TextView t=new TextView(this);t.setText(getIntent().getStringExtra("name"));t.setTextColor(Color.WHITE);t.setTextSize(18);t.setPadding(20,20,20,20);root.addView(t);
        player=new VideoView(this);root.addView(player,new LinearLayout.LayoutParams(-1,0,1));
        MediaController controls=new MediaController(this);controls.setAnchorView(player);player.setMediaController(controls);
        player.setOnErrorListener((m,w,e)->{Toast.makeText(this,"이 파일을 재생할 수 없습니다.",Toast.LENGTH_LONG).show();return true;});
        LinearLayout row=new LinearLayout(this);root.addView(row);Button play=new Button(this),pause=new Button(this);play.setText("재생");pause.setText("일시정지");row.addView(play,new LinearLayout.LayoutParams(0,-2,1));row.addView(pause,new LinearLayout.LayoutParams(0,-2,1));play.setOnClickListener(v->player.start());pause.setOnClickListener(v->player.pause());
        setContentView(root);position=b==null?0:b.getInt("pos");player.setVideoURI(getIntent().getData());player.setOnPreparedListener(m->{player.seekTo(position);player.start();controls.show(3000);});
    }
    @Override protected void onPause(){if(player!=null){position=player.getCurrentPosition();player.pause();}super.onPause();}
    @Override protected void onSaveInstanceState(Bundle b){b.putInt("pos",player.getCurrentPosition());super.onSaveInstanceState(b);}
    @Override protected void onDestroy(){if(player!=null)player.stopPlayback();super.onDestroy();}
}
