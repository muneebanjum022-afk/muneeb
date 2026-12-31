package com.mycar.home;
import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.location.*;
import android.webkit.*;
import android.media.*;
import android.media.MediaPlayer;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK_PHOTO = 1, PICK_SOUND = 3;
    private MediaPlayer player;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock, date, drive, carName, subtitle, song;
    private ImageView photo;
    private SeekBar volume;
    private TextView temp;
    private WebView map;
    private int seconds;
    private AudioManager audio;
    private final long started = SystemClock.elapsedRealtime();

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Date now = new Date();
            clock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(now));
            date.setText(new SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(now));
            drive.setText((SystemClock.elapsedRealtime() - started) / 60000 + " min drive");
            song.setText(nowPlaying());
            volume.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
            if (seconds++ % 60 == 0) updatePlace();
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void attachBaseContext(Context base) { super.attachBaseContext(Ui.scaled(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("car", MODE_PRIVATE);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        build();
        if (state == null) welcome();
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
        }
    }

    private void build() {
        LinearLayout root = Ui.box(this, LinearLayout.VERTICAL);
        root.setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[]{Color.rgb(16, 34, 38), Ui.BG, Ui.BG}));
        root.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));

        LinearLayout top = Ui.box(this, LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        clock = Ui.text(this, "", 46, Color.WHITE);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        top.addView(clock, Ui.lp(this, -2, -2, 0));
        LinearLayout names = Ui.box(this, LinearLayout.VERTICAL);
        carName = Ui.text(this, prefs.getString("car", "HONDA CIVIC"), 24, Color.WHITE);
        carName.setLetterSpacing(0.15f);
        subtitle = Ui.text(this, prefs.getString("sub", "1.8 i-VTEC"), 12, Ui.RED);
        names.addView(carName);
        names.addView(subtitle);
        top.addView(names, Ui.lp(this, 0, -2, 1));
        date = Ui.text(this, "", 16, Color.WHITE);
        temp = Ui.text(this, "--\u00B0C", 16, Ui.GREY);
        LinearLayout info = Ui.box(this, LinearLayout.VERTICAL);
        info.addView(date);
        info.addView(temp);
        top.addView(info, Ui.lp(this, -2, -2, 0));
        root.addView(top);

        LinearLayout middle = Ui.box(this, LinearLayout.HORIZONTAL);
        LinearLayout stage = Ui.box(this, LinearLayout.VERTICAL);
        photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setOnClickListener(v -> pickPhoto());
        stage.addView(photo, Ui.lp(this, -1, 0, 1));
        loadPhoto();
        drive = Ui.text(this, "", 13, Ui.GREY);
        stage.addView(drive);
        middle.addView(stage, Ui.lp(this, 0, -1, 3));

        LinearLayout right = Ui.box(this, LinearLayout.VERTICAL);
        FrameLayout mapCard = new FrameLayout(this);
        mapCard.setBackground(Ui.round(this, Ui.CARD));
        mapCard.setClipToOutline(true);
        map = new WebView(this);
        map.getSettings().setJavaScriptEnabled(true);
        map.setWebViewClient(new WebViewClient());
        map.setBackgroundColor(Ui.CARD);
        mapCard.addView(map, -1, -1);
        View tap = new View(this);
        tap.setOnClickListener(v -> openMaps());
        mapCard.addView(tap, -1, -1);
        right.addView(mapCard, Ui.lp(this, -1, 0, 5));

        LinearLayout music = Ui.box(this, LinearLayout.VERTICAL);
        music.setBackground(Ui.round(this, Ui.CARD));
        music.setGravity(Gravity.CENTER);
        music.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        song = Ui.text(this, "Nothing playing", 15, Color.WHITE);
        song.setMaxLines(2);
        song.setOnClickListener(v -> {
            if (!canReadSongs()) open(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        });
        music.addView(song, Ui.lp(this, -1, -2, 0));
        LinearLayout keys = Ui.box(this, LinearLayout.HORIZONTAL);
        keys.addView(Ui.button(this, "\u23EE", () -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)), Ui.lp(this, 0, -2, 1));
        keys.addView(Ui.button(this, "\u23EF", () -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)), Ui.lp(this, 0, -2, 1));
        keys.addView(Ui.button(this, "\u23ED", () -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)), Ui.lp(this, 0, -2, 1));
        music.addView(keys);
        volume = new SeekBar(this);
        volume.setMax(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        volume.getProgressDrawable().setTint(Ui.RED);
        volume.getThumb().setTint(Ui.RED);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) audio.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        music.addView(volume, Ui.lp(this, -1, -2, 0));
        right.addView(music, Ui.lp(this, -1, 0, 5));
        middle.addView(right, Ui.lp(this, 0, -1, 2));
        root.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout dock = Ui.box(this, LinearLayout.HORIZONTAL);
        addDock(dock, "\uD83E\uDDED  Maps", this::openMaps);
        addDock(dock, "\uD83C\uDFB5  Music", () -> open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)));
        addDock(dock, "\uD83D\uDCDE  Phone", () -> open(new Intent(Intent.ACTION_DIAL)));
        addDock(dock, "\u23F1  Engine", () -> startActivity(new Intent(this, EngineActivity.class)));
        addDock(dock, "\u25A6  Apps", this::showApps);
        addDock(dock, "\u2699  Setup", this::showSettings);
        root.addView(dock);
        setContentView(root);
    }

    private void addDock(LinearLayout dock, String label, Runnable r) {
        dock.addView(Ui.button(this, label, r), Ui.lp(this, 0, -2, 1));
    }

    /** Centres the map on the last known position and refreshes the outside temperature. */
    private void updatePlace() {
        if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location best = null;
        for (String provider : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(provider);
            if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
        }
        if (best == null) {
            for (String provider : lm.getProviders(true)) {
                lm.requestSingleUpdate(provider, new LocationListener() {
                    @Override public void onLocationChanged(Location l) {}
                    @Override public void onStatusChanged(String p, int status, Bundle extras) {}
                    @Override public void onProviderEnabled(String p) {}
                    @Override public void onProviderDisabled(String p) {}
                }, Looper.getMainLooper());
            }
            return;
        }
        final double lat = best.getLatitude(), lon = best.getLongitude();
        map.loadUrl(String.format(Locale.US,
            "https://www.openstreetmap.org/export/embed.html?bbox=%f,%f,%f,%f&layer=mapnik&marker=%f,%f",
            lon - 0.006, lat - 0.004, lon + 0.006, lat + 0.004, lat, lon));
        new Thread(() -> {
            try (InputStream in = new java.net.URL(String.format(Locale.US,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f&current_weather=true", lat, lon)).openStream();
                 Scanner sc = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
                double t = new org.json.JSONObject(sc.next()).getJSONObject("current_weather").getDouble("temperature");
                runOnUiThread(() -> temp.setText(Math.round(t) + "\u00B0C outside"));
            } catch (Exception ignored) {}
        }).start();
    }

    private void open(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(this, "No app found for this", Toast.LENGTH_SHORT).show();
        }
    }

    private void openMaps() { open(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))); }

    private void mediaKey(int code) {
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    private boolean canReadSongs() {
        String on = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return on != null && on.contains(getPackageName() + "/");
    }

    private String nowPlaying() {
        if (!canReadSongs()) return "Tap here to allow song titles";
        try {
            MediaSessionManager m = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            for (MediaController c : m.getActiveSessions(new ComponentName(this, MediaListener.class))) {
                MediaMetadata d = c.getMetadata();
                if (d == null) continue;
                String title = d.getString(MediaMetadata.METADATA_KEY_TITLE);
                String artist = d.getString(MediaMetadata.METADATA_KEY_ARTIST);
                if (title != null) return artist == null ? title : title + "\n" + artist;
            }
        } catch (SecurityException ignored) {}
        return "Nothing playing";
    }

    private void showApps() {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(main, 0);
        apps.sort(Comparator.comparing(a -> a.loadLabel(getPackageManager()).toString().toLowerCase()));
        String[] names = new String[apps.size()];
        for (int i = 0; i < names.length; i++) names[i] = apps.get(i).loadLabel(getPackageManager()).toString();
        new AlertDialog.Builder(this).setTitle("Apps").setItems(names, (d, i) -> {
            ResolveInfo a = apps.get(i);
            open(new Intent(main).setClassName(a.activityInfo.packageName, a.activityInfo.name));
        }).show();
    }

    private void showSettings() {
        LinearLayout form = Ui.box(this, LinearLayout.VERTICAL);
        EditText name = field(form, "Your name", "name", "");
        EditText car = field(form, "Car name", "car", "HONDA CIVIC");
        EditText sub = field(form, "Small line above car name", "sub", "1.8 i-VTEC");
        form.addView(Ui.button(this, "Choose welcome sound", () -> {
            try {
                startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("audio/*"), PICK_SOUND);
            } catch (ActivityNotFoundException ex) {
                Toast.makeText(this, "Install a file manager to pick a sound", Toast.LENGTH_LONG).show();
            }
        }), Ui.lp(this, -1, -2, 0));
        form.addView(Ui.button(this, "Use the default beep", () -> {
            deleteFile("welcome.snd");
            Toast.makeText(this, "Default beep set", Toast.LENGTH_SHORT).show();
        }), Ui.lp(this, -1, -2, 0));
        form.addView(Ui.button(this, "Colour theme", () -> new AlertDialog.Builder(this).setItems(Ui.THEMES, (d, i) -> {
            prefs.edit().putInt("theme", i).apply();
            recreate();
        }).show()), Ui.lp(this, -1, -2, 0));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        new AlertDialog.Builder(this).setTitle("Setup").setView(scroll)
            .setPositiveButton("Save", (d, w) -> {
                prefs.edit().putString("name", name.getText().toString()).putString("car", car.getText().toString())
                    .putString("sub", sub.getText().toString()).apply();
                carName.setText(car.getText());
                subtitle.setText(sub.getText());
            })
            .setNeutralButton("Car photo", (d, w) -> pickPhoto())
            .setNegativeButton("Android settings", (d, w) -> open(new Intent(Settings.ACTION_SETTINGS)))
            .show();
    }

    private EditText field(LinearLayout form, String hint, String key, String def) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setText(prefs.getString(key, def));
        form.addView(e);
        return e;
    }

    private void pickPhoto() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), PICK_PHOTO);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Install a file manager to pick a photo", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        String file = request == PICK_SOUND ? "welcome.snd" : "car.img";
        try (InputStream in = getContentResolver().openInputStream(data.getData());
             OutputStream out = openFileOutput(file, MODE_PRIVATE)) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        } catch (Exception e) {
            Toast.makeText(this, "Could not read that file", Toast.LENGTH_SHORT).show();
        }
        loadPhoto();
    }

    private void loadPhoto() {
        String path = new File(getFilesDir(), "car.img").getPath();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        o.inSampleSize = 1;
        while (o.outWidth / o.inSampleSize > 1600) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap bm = BitmapFactory.decodeFile(path, o);
        if (bm != null) photo.setImageBitmap(bm);
        else photo.setImageResource(R.drawable.car);
    }

    private void welcome() {
        String name = prefs.getString("name", "");
        Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.setContentView(Ui.text(this, "Welcome back" + (name.isEmpty() ? "" : ", " + name) + "\n" + carName.getText(), 32, Color.WHITE));
        d.show();
        File sound = new File(getFilesDir(), "welcome.snd");
        if (sound.exists()) {
            try {
                player = new MediaPlayer();
                player.setDataSource(sound.getPath());
                player.prepare();
                player.start();
                handler.postDelayed(() -> { player.release(); player = null; }, 15000);
                handler.postDelayed(() -> { if (!isDestroyed() && d.isShowing()) d.dismiss(); }, 2500);
                return;
            } catch (IOException e) {
                player.release();
                player = null;
            }
        }
        ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
        tone.startTone(ToneGenerator.TONE_PROP_ACK, 600);
        handler.postDelayed(() -> {
            tone.release();
            if (!isDestroyed() && d.isShowing()) d.dismiss();
        }, 2500);
    }

    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(tick); }
    /** A home screen should not close on Back. */
    @Override public void onBackPressed() {}
}
