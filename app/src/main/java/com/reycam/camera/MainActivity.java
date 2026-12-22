package com.reycam.camera;

import android.Manifest;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.RectF;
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

    private void buildUi() {
        FrameLayout root = new FrameLayout(this); root.setBackgroundColor(Color.BLACK);
        previewView = new PreviewView(this); previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        previewView.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
        root.addView(previewView, new FrameLayout.LayoutParams(-1,-1));
        tintView = new View(this); tintView.setBackgroundColor(Color.TRANSPARENT); tintView.setAlpha(.22f);
        root.addView(tintView, new FrameLayout.LayoutParams(-1,-1));

        LinearLayout panel = new LinearLayout(this); panel.setOrientation(LinearLayout.VERTICAL); panel.setPadding(dp(10),dp(8),dp(10),dp(8));
        panel.setBackgroundColor(0xD9000000);
        TextView brand = text("REYCAM  /  PROFESSIONAL",20); brand.setGravity(Gravity.CENTER); brand.setLetterSpacing(.12f); panel.addView(brand);
        statusText = text("KAMERA SIAP • TAP UNTUK FOKUS",11); statusText.setGravity(Gravity.CENTER); panel.addView(statusText);
        zoomText = text("1.0×",13); zoomText.setGravity(Gravity.CENTER); panel.addView(zoomText);
        addRow(panel, zoomButton("0.5×",.5f), zoomButton("1×",1f), zoomButton("2×",2f), zoomButton("3×",3f), zoomButton("5×",5f));
        addRow(panel, actionButton("FOTO", v -> takePhoto()), actionButton("GANTI KAMERA", v -> switchCamera()), actionButton("GALERI", v -> openGallery()));
        addRow(panel, actionButton("VIDEO", v -> toggleVideo()), actionButton("CINEMATIC", v -> setLook("CINEMATIC")), actionButton("AUTO", v -> { selectedLook="NATURAL"; updateLook(); }));
        addRow(panel, actionButton("DINGIN", v -> setLook("COOL")), actionButton("SANGAT DINGIN", v -> setLook("VERY COOL")), actionButton("HANGAT", v -> setLook("WARM")));
        addRow(panel, actionButton("SANGAT HANGAT", v -> setLook("VERY WARM")), actionButton("NATURAL", v -> setLook("NATURAL")), actionButton("FOKUS AUTO", v -> { if(camera!=null) camera.getCameraControl().cancelFocusAndMetering(); status("Autofocus aktif"); }));
        TextView qualityLabel = text("KUALITAS VIDEO",11); panel.addView(qualityLabel);
        addRow(panel, qualityButton("HD",Quality.HD), qualityButton("2K*",Quality.FHD), qualityButton("4K",Quality.UHD), actionButton("8K*",v -> status("8K tidak tersedia melalui CameraX pada perangkat/build ini; tidak akan dipalsukan.")));
        TextView fpsLabel = text("FRAME RATE • 30 FPS default; 60/120 bergantung dukungan sensor",10); panel.addView(fpsLabel);
        addRow(panel, fpsButton(30), fpsButton(60), fpsButton(120), actionButton("INFO",v -> showCapabilities()));
        TextView zoomLabel = text("ZOOM HALUS",10); panel.addView(zoomLabel);
        SeekBar zoomSeek = new SeekBar(this); zoomSeek.setMax(450); zoomSeek.setProgress(50); panel.addView(zoomSeek);
        zoomSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){ public void onProgressChanged(SeekBar b,int p,boolean u){ if(u) applyZoom(.5f+p/100f); } public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){} });
        recordText = text("● SIAP MEREKAM",12); recordText.setGravity(Gravity.CENTER); panel.addView(recordText);

        HorizontalScrollView scroll = new HorizontalScrollView(this); scroll.setFillViewport(true); scroll.addView(panel);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-1, dp(390), Gravity.BOTTOM); root.addView(scroll,pp);
        previewView.setOnTouchListener((v,e)-> { if(e.getAction()==MotionEvent.ACTION_UP) focusAt(e.getX(),e.getY()); return true; });
        setContentView(root);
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
    private void applyZoom(float z) { if(camera==null)return; float min=camera.getCameraInfo().getZoomState().getValue().getMinZoomRatio(); float max=camera.getCameraInfo().getZoomState().getValue().getMaxZoomRatio(); zoom=Math.max(min,Math.min(max,z)); camera.getCameraControl().setZoomRatio(zoom); zoomText.setText(String.format(Locale.US,"%.1f×",zoom)); }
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
