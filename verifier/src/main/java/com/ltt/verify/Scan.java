package com.ltt.verify;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
import android.view.Gravity;
import com.google.mlkit.vision.codescanner.*;
import com.google.mlkit.vision.barcode.common.Barcode;
import java.net.*;
import java.io.*;
import org.json.JSONObject;

public class Scan extends Activity {
    private static final String BASE="https://lake-town-turf-admin.netlify.app/.netlify/functions/verify-receipt?token=";
    private TextView status, details;
    private Button scan;
    private int generation;
    private TextView label(LinearLayout box,int size,int color){
        TextView t=new TextView(this);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setPadding(0,24,0,24);
        box.addView(t);
        return t;
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView page=new ScrollView(this);
        page.setFillViewport(true);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        int p=(int)(28*getResources().getDisplayMetrics().density);
        box.setPadding(p,3*p,p,3*p);
        page.addView(box);
        setContentView(page);
        label(box,16,0xff006747).setText("LAKE TOWN TURF   /   OFFICE");
        status=label(box,30,0xff102c23);
        details=label(box,19,0xff233931);
        scan=new Button(this);
        scan.setBackgroundColor(0xff006747);
        scan.setTextColor(-1);
        scan.setText("Scan receipt");
        box.addView(scan,-1,2*p);
        reset();
        scan.setOnClickListener(v->{
            int id=++generation;
            scan.setEnabled(false);
            status.setText("Scanning…");
            details.setText("");
            GmsBarcodeScanning.getClient(this,new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()).startScan()
                .addOnCanceledListener(this,this::reset)
                .addOnFailureListener(this,e->show(id,"Scanner unavailable","Check Google Play services and internet access.",false))
                .addOnSuccessListener(this,code->{
                    String value=code.getRawValue();
                    if(value==null || !value.startsWith(BASE) || !value.substring(BASE.length()).matches("[A-Za-z0-9_-]{43}")){
                        show(id,"Invalid QR","Scan the code on a Lake Town Turf receipt.",false);
                        return;
                    }
                    status.setText("Checking booking…");
                    new Thread(()->check(id,value)).start();
                });
        });
    }
    void reset(){
        generation++;
        status.setTextColor(0xff102c23);
        status.setText("Verify a receipt");
        details.setText("Scan the QR on the player’s receipt. Compare the player, date and time with the booking shown here.");
        scan.setEnabled(true);
    }
    void show(int id,String title,String text,boolean ok){
        if(id!=generation)return;
        status.setTextColor(ok?0xff006747:0xffa33322);
        status.setText(title);
        details.setText(text);
        scan.setEnabled(true);
        scan.postDelayed(()->{if(id==generation)reset();},45000);
    }
    void check(int id,String value){
        HttpURLConnection c=null;
        try{
            c=(HttpURLConnection)new URL(value+"&format=json").openConnection();
            c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            if(c.getResponseCode()!=200)throw new IOException();
            try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"))){
                JSONObject data=new JSONObject(r.readLine());
                runOnUiThread(()->show(id,data.optString("title"),data.optString("details"),data.optBoolean("ok")));
            }
        }catch(Exception e){
            runOnUiThread(()->show(id,"Unable to verify","Check your connection and scan again before entry.",false));
        }finally{if(c!=null)c.disconnect();}
    }
}
