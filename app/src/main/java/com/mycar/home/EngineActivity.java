package com.mycar.home;
import android.Manifest;
import android.app.*;
import android.bluetooth.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.*;

/** Live readings from a paired ELM327 Bluetooth OBD-II adapter. */
public class EngineActivity extends Activity {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final String[] LABELS = {"RPM", "Speed km/h", "Coolant °C", "Throttle %", "Engine load %", "Intake air °C", "Intake kPa", "Battery"};
    private static final String[] PIDS = {"010C", "010D", "0105", "0111", "0104", "010F", "010B", "ATRV"};
    private final TextView[] values = new TextView[LABELS.length];
    private TextView status;
    private volatile String request;
    private volatile boolean timing;
    private long lastAlarm;
    private volatile boolean running;
    private volatile BluetoothSocket socket;

    private Dial rpm, speed;

    @Override protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Ui.scaled(base)); }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = Ui.box(this, LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        LinearLayout top = Ui.box(this, LinearLayout.HORIZONTAL);
        top.addView(Ui.button(this, "Back", this::finish), Ui.lp(this, -2, -2, 0));
        status = Ui.text(this, "Not connected", 15, Ui.GREY);
        top.addView(status, Ui.lp(this, 0, -2, 1));
        top.addView(Ui.button(this, "Choose adapter", this::choose), Ui.lp(this, -2, -2, 0));
        root.addView(top);
        LinearLayout dials = Ui.box(this, LinearLayout.HORIZONTAL);
        rpm = new Dial(this, "RPM", 8000);
        speed = new Dial(this, "km/h", 220);
        dials.addView(rpm, Ui.lp(this, 0, -1, 1));
        dials.addView(speed, Ui.lp(this, 0, -1, 1));
        root.addView(dials, new LinearLayout.LayoutParams(-1, 0, 3));
        LinearLayout row = null;
        for (int i = 2; i < LABELS.length; i++) {
            if ((i - 2) % 3 == 0) {
                row = Ui.box(this, LinearLayout.HORIZONTAL);
                root.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
            }
            LinearLayout card = Ui.box(this, LinearLayout.VERTICAL);
            card.setGravity(android.view.Gravity.CENTER);
            card.setBackground(Ui.round(this, Ui.CARD));
            values[i] = Ui.text(this, "--", 26, Color.WHITE);
            card.addView(values[i]);
            card.addView(Ui.text(this, LABELS[i], 14, Ui.RED));
            row.addView(card, Ui.lp(this, 0, -1, 1));
        }
        LinearLayout tools = Ui.box(this, LinearLayout.HORIZONTAL);
        tools.addView(Ui.button(this, "Check engine codes", () -> ask("read")), Ui.lp(this, 0, -2, 1));
        tools.addView(Ui.button(this, "Clear codes", () -> new AlertDialog.Builder(this)
            .setMessage("Turn the ignition on with the engine off. Clearing removes the warning light but does not repair the fault. Note the codes first.")
            .setPositiveButton("Clear", (d, w) -> ask("clear")).setNegativeButton("Cancel", null).show()), Ui.lp(this, 0, -2, 1));
        tools.addView(Ui.button(this, "0-100 timer", () -> {
            if (!running) { status.setText("Connect the adapter first"); return; }
            timing = !timing;
            status.setText(timing ? "Timer on. Stop the car to get ready. Closed roads only." : "Live from your car");
        }), Ui.lp(this, 0, -2, 1));
        root.addView(tools);
        setContentView(root);
    }

    private void choose() {
        if (Build.VERSION.SDK_INT >= 31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
            return;
        }
        BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        if (bt == null || !bt.isEnabled()) { status.setText("Turn Bluetooth on first"); return; }
        List<BluetoothDevice> list = new ArrayList<>(bt.getBondedDevices());
        if (list.isEmpty()) { status.setText("Pair the OBD adapter in Android Bluetooth settings first"); return; }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).getName() + "  " + list.get(i).getAddress();
        new AlertDialog.Builder(this).setItems(names, (d, i) -> connect(list.get(i))).show();
    }

    private void connect(BluetoothDevice device) {
        stop();
        running = true;
        status.setText("Connecting...");
        new Thread(() -> {
            try (BluetoothSocket s = device.createRfcommSocketToServiceRecord(SPP)) {
                socket = s;
                s.connect();
                InputStream in = s.getInputStream();
                OutputStream out = s.getOutputStream();
                for (String cmd : new String[]{"ATZ", "ATE0", "ATL0", "ATS0", "ATSP0"}) send(in, out, cmd);
                show(status, "Live from your car");
                boolean can = send(in, out, "0100") != null && send(in, out, "ATDPN").matches("A?[6-9]");
                long start = 0;
                boolean ready = false;
                while (running && socket == s) {
                    String job = request;
                    if (job != null) {
                        request = null;
                        if (job.equals("read")) popup(Codes.read(send(in, out, "03"), can));
                        else popup(send(in, out, "04").contains("44") ? "Codes cleared." : "The car did not accept it. Try with the engine off.");
                    }
                    if (timing) {
                        String v = decode("010D", send(in, out, "010D"));
                        runOnUiThread(() -> speed.set(v));
                        if (v.equals("--")) continue;
                        int kmh = Integer.parseInt(v);
                        if (kmh == 0) { if (!ready || start != 0) show(status, "Ready. Go when safe."); ready = true; start = 0; }
                        else if (ready && start == 0) start = SystemClock.elapsedRealtime();
                        if (start != 0 && kmh >= 100) {
                            show(status, String.format(Locale.US, "0-100 km/h: %.1f s", (SystemClock.elapsedRealtime() - start) / 1000.0));
                            start = 0;
                            ready = false;
                        }
                        continue;
                    }
                    for (int i = 0; i < PIDS.length && running; i++) {
                        String v = decode(PIDS[i], send(in, out, PIDS[i]));
                        if (i == 0) runOnUiThread(() -> rpm.set(v));
                        else if (i == 1) runOnUiThread(() -> speed.set(v));
                        else show(values[i], v);
                        warn(PIDS[i], v);
                    }
                }
            } catch (IOException e) {
                if (running) show(status, "Connection lost. Is the ignition on?");
            }
        }).start();
    }

    private String send(InputStream in, OutputStream out, String cmd) throws IOException {
        out.write((cmd + "\r").getBytes("US-ASCII"));
        out.flush();
        StringBuilder r = new StringBuilder();
        for (int c; (c = in.read()) != '>'; ) {
            if (c < 0) throw new IOException("closed");
            r.append((char) c);
        }
        return r.toString().trim();
    }

    static String decode(String pid, String reply) {
        if (pid.equals("ATRV")) return reply;
        String hex = reply.replaceAll("[\\s]", "");
        int at = hex.indexOf("41" + pid.substring(2));
        if (at < 0) return "--";
        try {
            int a = Integer.parseInt(hex.substring(at + 4, at + 6), 16);
            switch (pid) {
                case "010C": return String.valueOf((a * 256 + Integer.parseInt(hex.substring(at + 6, at + 8), 16)) / 4);
                case "0105": case "010F": return String.valueOf(a - 40);
                case "0111": case "0104": return String.valueOf(a * 100 / 255);
                default: return String.valueOf(a);
            }
        } catch (RuntimeException e) {
            return "--";
        }
    }

    private void ask(String job) {
        if (!running) status.setText("Connect the adapter first");
        else { timing = false; request = job; }
    }

    private void popup(String message) {
        runOnUiThread(() -> { if (!isFinishing()) new AlertDialog.Builder(this).setMessage(message).setPositiveButton("OK", null).show(); });
    }

    private void warn(String pid, String value) {
        String problem = null;
        try {
            if (pid.equals("0105") && Integer.parseInt(value) >= 105) problem = "ENGINE HOT: " + value + " C. Stop safely.";
            if (pid.equals("ATRV") && Float.parseFloat(value.replace("V", "")) < 11.8f) problem = "LOW BATTERY: " + value;
        } catch (NumberFormatException ignored) {}
        if (problem == null || SystemClock.elapsedRealtime() - lastAlarm < 30000) return;
        lastAlarm = SystemClock.elapsedRealtime();
        show(status, problem);
        ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 100);
        tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1500);
        new Handler(Looper.getMainLooper()).postDelayed(tone::release, 2000);
    }

    private void show(TextView t, String s) { runOnUiThread(() -> t.setText(s)); }

    private void stop() {
        running = false;
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }

    @Override protected void onDestroy() { stop(); super.onDestroy(); }
}
