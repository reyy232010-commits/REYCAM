package com.reycam.camera;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.animation.ValueAnimator;
import android.view.animation.DecelerateInterpolator;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.MediaStoreOutputOptions;
import androidx.camera.video.PendingRecording;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.FallbackStrategy;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

public class MainActivity extends ComponentActivity {
    private PreviewView previewView;
    private View tintView;
    private TextView statusText, zoomText, recordText;
    private ProcessCameraProvider cameraProvider;
    private Camera camera;
    private ImageCapture imageCapture;
    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private boolean frontCamera = false;
    private boolean recordingNow = false;
    private float zoom = 1f;
    private Quality selectedQuality = Quality.FHD;
    private String selectedLook = "NATURAL";
    private int selectedFps = 30;
    private LinearLayout formatPanel;
    private ValueAnimator zoomAnimator;
    private TextView modeLabel;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        if (hasPermissions()) startCamera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO}, 100);
    }

    private boolean hasPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private TextView text(String s, int size) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(Color.WHITE); t.setTextSize(size); return t;
    }
    private Button button(String s) {
        Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF25282D)); return b;
    }
    private void addRow(LinearLayout parent, View... views) {
        LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER); row.setOrientation(LinearLayout.HORIZONTAL);
        for (View v : views) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(46), 1); p.setMargins(dp(3), dp(2), dp(3), dp(2)); row.addView(v,p); }
        parent.addView(row, new LinearLayout.LayoutParams(-1, dp(50)));
    }

    private GradientDrawable shape(int color, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke); return d;
    }
    private TextView pill(String label) {
        TextView t=text(label,12); t.setGravity(Gravity.CENTER); t.setPadding(dp(13),dp(9),dp(13),dp(9));
        t.setBackground(shape(0xCC111116,0xFF34343B,28)); return t;
    }
    private void buildUi() {
        FrameLayout root=new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        previewView=new PreviewView(this); previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        root.addView(previewView,new FrameLayout.LayoutParams(-1,-1));
        tintView=new View(this); tintView.setBackgroundColor(Color.TRANSPARENT); tintView.setAlpha(.22f);
        root.addView(tintView,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout top=new LinearLayout(this); top.setOrientation(LinearLayout.VERTICAL); top.setPadding(dp(16),dp(12),dp(16),dp(8));
        top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xCC000000,0x00000000}));
        LinearLayout topLine=new LinearLayout(this); topLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=text("REYCAM",17); brand.setTypeface(null,1); brand.setLetterSpacing(.12f);
        topLine.addView(brand,new LinearLayout.LayoutParams(0,dp(42),1));
        TextView ev=pill("EV  0.0"); topLine.addView(ev); top.addView(topLine);
        statusText=text("KAMERA SIAP",10); statusText.setGravity(Gravity.CENTER_VERTICAL);
        statusText.setPadding(dp(4),dp(2),dp(4),dp(4)); top.addView(statusText);
        LinearLayout tools=new LinearLayout(this); tools.setGravity(Gravity.CENTER_VERTICAL); tools.setPadding(0,dp(8),0,dp(4));
        TextView format=pill("2K  RES   30 FPS"); format.setOnClickListener(v->showFormatPanel());
        tools.addView(format);
        TextView ai=pill("AI"); ai.setTextColor(0xFFFFD84A); LinearLayout.LayoutParams aip=new LinearLayout.LayoutParams(-2,-2); aip.leftMargin=dp(8); tools.addView(ai,aip);
        View gap=new View(this); tools.addView(gap,new LinearLayout.LayoutParams(0,1,1));
        TextView flash=pill("✦"); tools.addView(flash);
        TextView lut=pill("LUT"); lut.setTextColor(0xFFFFD84A); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2); lp.leftMargin=dp(6); tools.addView(lut,lp); lut.setOnClickListener(v->showLookPanel());
        TextView more=pill("•••"); LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-2,-2); mp.leftMargin=dp(6); tools.addView(more,mp); more.setOnClickListener(v->showCapabilities());
        top.addView(tools); root.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));

        LinearLayout bottom=new LinearLayout(this); bottom.setOrientation(LinearLayout.VERTICAL); bottom.setGravity(Gravity.CENTER_HORIZONTAL); bottom.setPadding(dp(18),dp(10),dp(18),dp(22));
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,new int[]{0xE6000000,0x00000000}));
        zoomText=text("1.0×",13); zoomText.setGravity(Gravity.CENTER); zoomText.setTypeface(null,1);
        LinearLayout zoomRow=new LinearLayout(this); zoomRow.setGravity(Gravity.CENTER); zoomRow.addView(zoomButton("0.5×",.5f)); zoomRow.addView(zoomButton("1×",1f)); zoomRow.addView(zoomButton("2×",2f)); zoomRow.addView(zoomButton("3×",3f)); zoomRow.addView(zoomButton("5×",5f));
        bottom.addView(zoomRow); bottom.addView(zoomText);
        SeekBar zoomSeek=new SeekBar(this); zoomSeek.setMax(450); zoomSeek.setProgress(50); zoomSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFFFFD84A)); bottom.addView(zoomSeek,new LinearLayout.LayoutParams(dp(250),dp(24)));
        zoomSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int p,boolean u){if(u)applyZoom(.5f+p/100f);}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
        LinearLayout shutterRow=new LinearLayout(this); shutterRow.setGravity(Gravity.CENTER_VERTICAL); shutterRow.setPadding(dp(10),dp(8),dp(10),dp(8));
        TextView gallery=pill("▢"); gallery.setOnClickListener(v->openGallery()); shutterRow.addView(gallery);
        View spacer=new View(this); shutterRow.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        TextView shutter=text("●",34); shutter.setGravity(Gravity.CENTER); shutter.setTextColor(0xFFFF3B30); shutter.setBackground(shape(0xFF25252A,0xFF77777D,60));
        shutter.setOnClickListener(v->{if(recordingNow)toggleVideo();else if("FOTO".equals(modeLabel.getText().toString()))takePhoto();else toggleVideo();});
        shutterRow.addView(shutter,new LinearLayout.LayoutParams(dp(82),dp(82)));
        View spacer2=new View(this); shutterRow.addView(spacer2,new LinearLayout.LayoutParams(0,1,1));
        TextView flip=pill("↻"); flip.setOnClickListener(v->switchCamera()); shutterRow.addView(flip); bottom.addView(shutterRow);
        LinearLayout modes=new LinearLayout(this); modes.setGravity(Gravity.CENTER); modes.setPadding(dp(8),dp(6),dp(8),dp(6)); modes.setBackground(shape(0xCC111116,0xFF34343B,30));
        modeLabel=text("FOTO",12); modeLabel.setTextColor(0xFFFFD84A); modeLabel.setPadding(dp(14),dp(8),dp(14),dp(8));
        TextView video=text("VIDEO",12); video.setPadding(dp(14),dp(8),dp(14),dp(8)); video.setOnClickListener(v->{modeLabel.setText("VIDEO");status("MODE VIDEO");});
        TextView cinematic=text("SINEMATIK",12); cinematic.setPadding(dp(14),dp(8),dp(14),dp(8)); cinematic.setOnClickListener(v->{modeLabel.setText("VIDEO");setLook("CINEMATIC");status("MODE SINEMATIK • efek preview");});
        modeLabel.setOnClickListener(v->{modeLabel.setText("FOTO");}); modes.addView(modeLabel); modes.addView(cinematic); modes.addView(video); bottom.addView(modes);
        recordText=text("SIAP MEREKAM",10); recordText.setGravity(Gravity.CENTER); bottom.addView(recordText);
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        previewView.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_UP)focusAt(e.getX(),e.getY());return true;});
        setContentView(root);
    }

    private void showFormatPanel() {
        String[] items={"HD  •  720p","FHD  •  1080p","2K  •  profil terdekat","4K  •  jika didukung","8K  •  tidak tersedia di CameraX ini","24 FPS","30 FPS","60 FPS","120 FPS"};
        new android.app.AlertDialog.Builder(this).setTitle("FORMAT REYCAM").setItems(items,(d,w)->{
            if(w==0)selectedQuality=Quality.HD; else if(w==1||w==2)selectedQuality=Quality.FHD; else if(w==3)selectedQuality=Quality.UHD;
            else if(w>=5)selectedFps=new int[]{24,30,60,120}[w-5];
            if(w<=4){if(camera!=null&&!recordingNow)startCamera();status(items[w]+" • profil aktual mengikuti perangkat");}
            else status(selectedFps+" FPS dipilih; belum dijamin diterapkan pada encoder.");
        }).setNegativeButton("TUTUP",null).show();
    }
    private void showLookPanel() {
        String[] looks={"NATURAL","COOL","VERY COOL","WARM","VERY WARM","CINEMATIC"};
        new android.app.AlertDialog.Builder(this).setTitle("LOOK / LUT PREVIEW").setItems(looks,(d,w)->setLook(looks[w])).setNegativeButton("TUTUP",null).show();
    }

    private Button actionButton(String s, View.OnClickListener l) { Button b=button(s); b.setTextSize(10); b.setOnClickListener(l); return b; }
    private Button zoomButton(String s,float z) { return actionButton(s,v->applyZoom(z)); }
    private Button qualityButton(String s,Quality q) { return actionButton(s,v->{ selectedQuality=q; if(camera!=null && !recordingNow) startCamera(); status("Kualitas dipilih: "+s+"; perangkat memakai profil terdekat yang didukung."); }); }
    private Button fpsButton(int fps) { return actionButton(fps+" FPS",v->{selectedFps=fps; status(fps+" FPS dipilih; hasil aktual mengikuti dukungan kamera.");}); }
    private void status(String s) { statusText.setText(s); }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> future=ProcessCameraProvider.getInstance(this);
        future.addListener(()->{ try {
            cameraProvider=future.get();
            Preview preview=new Preview.Builder().build(); preview.setSurfaceProvider(previewView.getSurfaceProvider());
            imageCapture=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build();
            Recorder recorder=new Recorder.Builder().setQualitySelector(QualitySelector.from(selectedQuality,FallbackStrategy.lowerQualityOrHigherThan(Quality.SD))).build();
            videoCapture=VideoCapture.withOutput(recorder);
            CameraSelector selector=frontCamera?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
            cameraProvider.unbindAll(); camera=cameraProvider.bindToLifecycle(this,selector,preview,imageCapture,videoCapture);
            zoom=1f; applyZoom(zoom); status("KAMERA AKTIF • "+(frontCamera?"DEPAN":"BELAKANG"));
        } catch(Exception e){ status("Kamera gagal: "+e.getMessage()); Toast.makeText(this,"Kamera tidak dapat dibuka",Toast.LENGTH_LONG).show(); } },ContextCompat.getMainExecutor(this));
    }
    private void applyZoom(float z) {
        if(camera==null)return;
        float min=camera.getCameraInfo().getZoomState().getValue().getMinZoomRatio();
        float max=camera.getCameraInfo().getZoomState().getValue().getMaxZoomRatio();
        final float target=Math.max(min,Math.min(max,z));
        if(zoomAnimator!=null)zoomAnimator.cancel();
        zoomAnimator=ValueAnimator.ofFloat(zoom,target); zoomAnimator.setDuration(260); zoomAnimator.setInterpolator(new DecelerateInterpolator());
        zoomAnimator.addUpdateListener(a->{zoom=(Float)a.getAnimatedValue();camera.getCameraControl().setZoomRatio(zoom);zoomText.setText(String.format(Locale.US,"%.1f×",zoom));});
        zoomAnimator.start();
    }
    private void switchCamera() { if(recordingNow){status("Hentikan video sebelum mengganti kamera");return;} frontCamera=!frontCamera; startCamera(); }
    private void focusAt(float x,float y) { if(camera==null)return; MeteringPoint p=previewView.getMeteringPointFactory().createPoint(x,y); FocusMeteringAction a=new FocusMeteringAction.Builder(p,FocusMeteringAction.FLAG_AF|FocusMeteringAction.FLAG_AE).setAutoCancelDuration(3,TimeUnit.SECONDS).build(); camera.getCameraControl().startFocusAndMetering(a); status("FOKUS MANUAL • AREA DIPILIH"); }

    private void takePhoto() {
        if(imageCapture==null)return;
        String name="REYCAM_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date())+".jpg";
        ContentValues values=new ContentValues(); values.put(MediaStore.MediaColumns.DISPLAY_NAME,name); values.put(MediaStore.MediaColumns.MIME_TYPE,"image/jpeg");
        if(Build.VERSION.SDK_INT>=29) values.put(MediaStore.Images.Media.RELATIVE_PATH,"DCIM/REYCAM");
        ImageCapture.OutputFileOptions opts=new ImageCapture.OutputFileOptions.Builder(getContentResolver(),MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values).build();
        imageCapture.takePicture(opts,ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){ public void onImageSaved(ImageCapture.OutputFileResults r){status("FOTO TERSIMPAN DI GALERI");Toast.makeText(MainActivity.this,"Foto tersimpan",Toast.LENGTH_SHORT).show();} public void onError(ImageCaptureException e){status("Gagal menyimpan foto");} });
    }
    private void toggleVideo() { if(recordingNow) stopVideo(); else startVideo(); }
    private void startVideo() {
        if(videoCapture==null)return;
        String name="REYCAM_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date())+".mp4";
        ContentValues values=new ContentValues(); values.put(MediaStore.MediaColumns.DISPLAY_NAME,name); values.put(MediaStore.MediaColumns.MIME_TYPE,"video/mp4");
        if(Build.VERSION.SDK_INT>=29) values.put(MediaStore.Video.Media.RELATIVE_PATH,"DCIM/REYCAM");
        MediaStoreOutputOptions output=new MediaStoreOutputOptions.Builder(getContentResolver(),MediaStore.Video.Media.EXTERNAL_CONTENT_URI).setContentValues(values).build();
        PendingRecording pending=videoCapture.getOutput().prepareRecording(this,output);
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) pending=pending.withAudioEnabled();
        recording=pending.start(ContextCompat.getMainExecutor(this),event->{ if(event instanceof VideoRecordEvent.Start){recordingNow=true;recordText.setText("● MEREKAM • TEKAN VIDEO UNTUK BERHENTI");status("VIDEO SEDANG DIREKAM");} else if(event instanceof VideoRecordEvent.Finalize){recordingNow=false;recordText.setText("● SIAP MEREKAM"); if(!((VideoRecordEvent.Finalize)event).hasError()){status("VIDEO TERSIMPAN DI GALERI");Toast.makeText(this,"Video tersimpan di DCIM/REYCAM",Toast.LENGTH_LONG).show();} else status("Rekaman gagal disimpan"); recording=null; }});
    }
    private void stopVideo(){ if(recording!=null){recording.stop();recordingNow=false;status("Menyimpan video...");} }
    private void openGallery(){ IntentHelper.openGallery(this); }
    private void setLook(String look){selectedLook=look;updateLook();}
    private void updateLook(){int c=Color.TRANSPARENT; switch(selectedLook){case "COOL":c=0x332C9BD6;break;case "VERY COOL":c=0x554078E8;break;case "WARM":c=0x33FF9B45;break;case "VERY WARM":c=0x55FF6A24;break;case "CINEMATIC":c=0x33202B45;break;default:c=Color.TRANSPARENT;} tintView.setBackgroundColor(c);status("LOOK PREVIEW: "+selectedLook);}
    private void showCapabilities(){ if(camera==null)return; float max=camera.getCameraInfo().getZoomState().getValue().getMaxZoomRatio(); String msg="Zoom maksimum perangkat: "+max+"×\nResolusi/FPS video dipilih melalui CameraX; 8K/120 FPS tidak dijamin."; new android.app.AlertDialog.Builder(this).setTitle("Kemampuan kamera").setMessage(msg).setPositiveButton("OK",null).show(); }

    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){super.onRequestPermissionsResult(requestCode,permissions,results);if(requestCode==100&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startCamera();else Toast.makeText(this,"Izin kamera dan mikrofon diperlukan",Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){if(recording!=null)recording.stop();super.onDestroy();}

    private static class IntentHelper { static void openGallery(android.content.Context c){ android.content.Intent i=new android.content.Intent(android.content.Intent.ACTION_VIEW,MediaStore.Images.Media.EXTERNAL_CONTENT_URI); try{c.startActivity(i);}catch(Exception e){Toast.makeText(c,"Galeri tidak ditemukan",Toast.LENGTH_SHORT).show();} } }
}
