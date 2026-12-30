package com.safar.car;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity implements LocationListener {
    private static final int PICK_PHOTO = 1, PICK_SOUND = 2, ASK_LOCATION = 3;
    private static final long AWAY_MS = 2 * 60 * 1000;

    private SharedPreferences prefs;
    private TextView greeting, carName, speed;
    private ImageView carPhoto;
    private TextToSpeech tts;
    private MediaPlayer player;
    private boolean ttsReady, welcomePending;
    private long leftAt = -1;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("safar", MODE_PRIVATE);
        buildScreen();
        welcomePending = true;
        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.US);
                ttsReady = true;
                if (welcomePending) welcome();
            }
        });
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, ASK_LOCATION);
        }
        if (!prefs.contains("name")) showNames();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private Button button(String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(18);
        b.setTextColor(Color.WHITE);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(30, 45, 70));
        bg.setCornerRadius(dp(18));
        b.setBackground(bg);
        b.setOnClickListener(action);
        return b;
    }

    private LinearLayout row(Button... buttons) {
        LinearLayout r = new LinearLayout(this);
        for (Button b : buttons) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(72), 1);
            p.setMargins(dp(6), dp(6), dp(6), dp(6));
            r.addView(b, p);
        }
        return r;
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(10));
        root.setBackgroundColor(Color.rgb(8, 12, 20));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextClock clock = new TextClock(this);
        clock.setTextSize(36);
        clock.setTextColor(Color.WHITE);
        greeting = text(24, Color.WHITE);
        speed = text(28, Color.rgb(77, 163, 255));
        speed.setText("-- km/h");
        top.addView(clock);
        top.addView(greeting, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(speed);
        root.addView(top);

        carPhoto = new ImageView(this);
        carPhoto.setScaleType(ImageView.ScaleType.FIT_CENTER);
        carPhoto.setContentDescription("Your car. Tap to choose a photo.");
        carPhoto.setOnClickListener(v -> pick("image/*", PICK_PHOTO));
        root.addView(carPhoto, new LinearLayout.LayoutParams(-1, 0, 1));
        carName = text(22, Color.LTGRAY);
        root.addView(carName);

        root.addView(row(
                button("Previous", v -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS)),
                button("Play / Pause", v -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)),
                button("Next", v -> media(KeyEvent.KEYCODE_MEDIA_NEXT))));
        root.addView(row(
                button("Maps", v -> open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")))),
                button("Phone", v -> open(new Intent(Intent.ACTION_DIAL))),
                button("Apps", v -> showApps()),
                button("Settings", v -> showSettings())));
        setContentView(root);
        refresh();
    }

    private String greetingText() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String part = h >= 5 && h < 12 ? "Good morning" : h >= 12 && h < 17 ? "Good afternoon" : "Good evening";
        String name = prefs.getString("name", "");
        return name.isEmpty() ? part : part + ", " + name;
    }

    private void refresh() {
        greeting.setText(greetingText());
        File photo = new File(getFilesDir(), "car");
        Bitmap bitmap = null;
        if (photo.exists()) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(photo.getPath(), o);
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1600) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            bitmap = BitmapFactory.decodeFile(photo.getPath(), o);
        }
        carPhoto.setImageBitmap(bitmap);
        String car = prefs.getString("car", "My Car");
        carName.setText(bitmap == null ? car + "  (tap above to add your car photo)" : car);
    }

    private void welcome() {
        welcomePending = false;
        File sound = new File(getFilesDir(), "sound");
        if (sound.exists()) {
            stopPlayer();
            player = new MediaPlayer();
            try {
                player.setDataSource(sound.getPath());
                player.prepare();
                player.start();
                return;
            } catch (Exception e) {
                stopPlayer();
            }
        }
        if (ttsReady) {
            tts.speak(greetingText() + ". Welcome to your " + prefs.getString("car", "car") + ".",
                    TextToSpeech.QUEUE_FLUSH, null, "welcome");
        }
    }

    private void stopPlayer() {
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private void media(int key) {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No app found for this", Toast.LENGTH_SHORT).show();
        }
    }

    private void showApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        Collections.sort(apps, new ResolveInfo.DisplayNameComparator(pm));
        CharSequence[] labels = new CharSequence[apps.size()];
        for (int i = 0; i < apps.size(); i++) labels[i] = apps.get(i).loadLabel(pm);
        new AlertDialog.Builder(this).setTitle("Apps").setItems(labels, (d, i) -> {
            ResolveInfo a = apps.get(i);
            open(new Intent(main).setClassName(a.activityInfo.packageName, a.activityInfo.name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }).show();
    }

    private void showSettings() {
        String[] items = {"Your name and car", "Car photo", "My own welcome sound",
                "Use spoken welcome", "Test welcome", "Android settings"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(items, (d, i) -> {
            if (i == 0) showNames();
            else if (i == 1) pick("image/*", PICK_PHOTO);
            else if (i == 2) pick("audio/*", PICK_SOUND);
            else if (i == 3) {
                new File(getFilesDir(), "sound").delete();
                welcome();
            } else if (i == 4) welcome();
            else open(new Intent(android.provider.Settings.ACTION_SETTINGS));
        }).show();
    }

    private void showNames() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        EditText name = new EditText(this);
        name.setHint("Your name");
        name.setSingleLine();
        name.setText(prefs.getString("name", ""));
        EditText car = new EditText(this);
        car.setHint("Your car, e.g. Corolla");
        car.setSingleLine();
        car.setText(prefs.getString("car", ""));
        box.addView(name);
        box.addView(car);
        new AlertDialog.Builder(this).setTitle("About you").setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String c = car.getText().toString().trim();
                    prefs.edit().putString("name", name.getText().toString().trim())
                            .putString("car", c.isEmpty() ? "My Car" : c).apply();
                    refresh();
                    welcome();
                }).show();
    }

    private void pick(String type, int request) {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(i, request);
        } catch (Exception e) {
            Toast.makeText(this, "Install a file manager first", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        File target = new File(getFilesDir(), request == PICK_PHOTO ? "car" : "sound");
        File temp = new File(getFilesDir(), "incoming");
        try (InputStream in = getContentResolver().openInputStream(data.getData());
             OutputStream out = new FileOutputStream(temp)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        } catch (Exception e) {
            temp.delete();
            Toast.makeText(this, "Could not read that file", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!temp.renameTo(target)) return;
        if (request == PICK_PHOTO) refresh();
        else welcome();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        // elapsedRealtime keeps counting while the head unit sleeps
        if (leftAt >= 0 && SystemClock.elapsedRealtime() - leftAt > AWAY_MS) welcome();
        leftAt = -1;
        startSpeed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        leftAt = SystemClock.elapsedRealtime();
        ((LocationManager) getSystemService(LOCATION_SERVICE)).removeUpdates(this);
    }

    @Override
    protected void onDestroy() {
        stopPlayer();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // This is the home screen, so Back does nothing
    }

    private void startSpeed() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (lm.getAllProviders().contains(LocationManager.GPS_PROVIDER)) {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
        }
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request == ASK_LOCATION) startSpeed();
    }

    @Override
    public void onLocationChanged(Location l) {
        speed.setText(l.hasSpeed() ? Math.round(l.getSpeed() * 3.6f) + " km/h" : "-- km/h");
    }

    @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
    @Override public void onProviderEnabled(String provider) { }
    @Override public void onProviderDisabled(String provider) { speed.setText("-- km/h"); }
}
