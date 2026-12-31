package com.mycar.home;
import android.app.*;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.media.*;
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
    private static final int PICK_PHOTO = 1;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private TextView clock, date, drive, carName, subtitle, song;
    private ImageView photo;
    private SeekBar volume;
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
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("car", MODE_PRIVATE);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        build();
        if (state == null) welcome();
    }

    private void build() {
        LinearLayout root = Ui.box(this, LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout rail = Ui.box(this, LinearLayout.VERTICAL);
        clock = Ui.text(this, "", 20, Color.WHITE);
        rail.addView(clock);
        addRail(rail, "Maps", this::openMaps);
        addRail(rail, "Music", () -> open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)));
        addRail(rail, "Phone", () -> open(new Intent(Intent.ACTION_DIAL)));
        addRail(rail, "Apps", this::showApps);
        addRail(rail, "Setup", this::showSettings);
        root.addView(rail, Ui.lp(this, Ui.dp(this, 90), -1, 0));

        LinearLayout center = Ui.box(this, LinearLayout.VERTICAL);
        subtitle = Ui.text(this, prefs.getString("sub", "1.8 i-VTEC"), 13, Ui.GREY);
        carName = Ui.text(this, prefs.getString("car", "HONDA CIVIC"), 28, Color.WHITE);
        center.addView(subtitle);
        center.addView(carName);
        photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setOnClickListener(v -> pickPhoto());
        center.addView(photo, Ui.lp(this, -1, 0, 1));
        loadPhoto();
        LinearLayout chips = Ui.box(this, LinearLayout.HORIZONTAL);
        drive = Ui.button(this, "", () -> {});
        date = Ui.button(this, "", () -> open(new Intent(Settings.ACTION_DATE_SETTINGS)));
        chips.addView(drive, Ui.lp(this, 0, -2, 1));
        chips.addView(date, Ui.lp(this, 0, -2, 1));
        chips.addView(Ui.button(this, "Engine", () -> startActivity(new Intent(this, EngineActivity.class))), Ui.lp(this, 0, -2, 1));
        center.addView(chips);
        root.addView(center, Ui.lp(this, 0, -1, 2));

        LinearLayout right = Ui.box(this, LinearLayout.VERTICAL);
        right.addView(Ui.button(this, "Tap to open maps", this::openMaps), Ui.lp(this, -1, 0, 1));
        LinearLayout music = Ui.box(this, LinearLayout.VERTICAL);
        music.setBackground(Ui.round(this, Ui.CARD));
        music.setGravity(Gravity.CENTER);
        song = Ui.text(this, "Nothing playing", 16, Color.WHITE);
        song.setMaxLines(2);
        song.setOnClickListener(v -> {
            if (!canReadSongs()) open(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
        });
        music.addView(song, Ui.lp(this, -1, -2, 0));
        LinearLayout keys = Ui.box(this, LinearLayout.HORIZONTAL);
        keys.addView(Ui.button(this, "⏮", () -> mediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)), Ui.lp(this, 0, -2, 1));
        keys.addView(Ui.button(this, "⏯", () -> mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)), Ui.lp(this, 0, -2, 1));
        keys.addView(Ui.button(this, "⏭", () -> mediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)), Ui.lp(this, 0, -2, 1));
        music.addView(keys);
        volume = new SeekBar(this);
        volume.setMax(audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) audio.setStreamVolume(AudioManager.STREAM_MUSIC, p, 0);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        music.addView(volume, Ui.lp(this, -1, -2, 0));
        right.addView(music, Ui.lp(this, -1, 0, 1));
        root.addView(right, Ui.lp(this, 0, -1, 1));
        setContentView(root);
    }

    private void addRail(LinearLayout rail, String label, Runnable r) {
        rail.addView(Ui.button(this, label, r), Ui.lp(this, -1, 0, 1));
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
        if (request != PICK_PHOTO || result != RESULT_OK || data == null || data.getData() == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData());
             OutputStream out = openFileOutput("car.img", MODE_PRIVATE)) {
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        } catch (Exception e) {
            Toast.makeText(this, "Could not read that photo", Toast.LENGTH_SHORT).show();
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
        else photo.setImageResource(android.R.drawable.ic_menu_camera);
    }

    private void welcome() {
        String name = prefs.getString("name", "");
        Dialog d = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.setContentView(Ui.text(this, "Welcome back" + (name.isEmpty() ? "" : ", " + name) + "\n" + carName.getText(), 32, Color.WHITE));
        d.show();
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
