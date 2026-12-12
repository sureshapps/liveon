package app.liveon.daily;

import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.io.OutputStream;
import java.util.Arrays;

public class Daily extends Activity {
    LinearLayout panel;
    TextView summary, status;
    EditText password;
    Button save;
    byte[] pending;
    String report, date;

    TextView label(String s, int size) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextSize(size);
        v.setTextColor(0xff10443e);
        v.setPadding(0,24,0,24);
        panel.addView(v);
        return v;
    }

    Button button(String s, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(s);
        b.setOnClickListener(action);
        panel.addView(b);
        return b;
    }

    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll = new ScrollView(this);
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int p = (int)(24 * getResources().getDisplayMetrics().density);
        panel.setPadding(p,p,p,p);
        scroll.setOnApplyWindowInsetsListener((v,i) -> {
            v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());
            return i;
        });
        scroll.addView(panel);
        setContentView(scroll);
        label("LiveOn",34);
        label("Yesterday’s screen activity",22);
        label("Usage access lets LiveOn read device events while open. Only the summary below is shared when you save. Turn access off anytime in Settings.",16);
        button("Manage usage access",v -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
        summary = label("",19);
        password = new EditText(this);
        password.setInputType(129);
        password.setHint("Passphrase · 12+ characters");
        password.setSaveEnabled(false);
        panel.addView(password);
        button("Test Windows sync · no activity data",v -> export(true));
        save = button("Encrypt and choose folder",v -> export(false));
        status = label("Use a unique passphrase. You’ll need it on Windows.",15);
    }

    protected void onResume() {
        super.onResume();
        if (pending != null) return;
        save.setEnabled(false);
        report = null;
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        if (ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),getPackageName()) != AppOpsManager.MODE_ALLOWED) {
            summary.setText("Allow LiveOn in Usage access to preview a report.");
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        date = today.minusDays(1).toString();
        long end = today.atStartOfDay(zone).toInstant().toEpochMilli();
        long start = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        UsageEvents events = getSystemService(UsageStatsManager.class).queryEvents(start-86400000L,end);
        UsageEvents.Event event = new UsageEvents.Event();
        long on = -1, duration = 0;
        int count = 0;
        boolean seen = false;
        while (events != null && events.getNextEvent(event)) {
            long t = event.getTimeStamp();
            switch (event.getEventType()) {
                case UsageEvents.Event.SCREEN_INTERACTIVE:
                    if (t >= start) { count++; seen = true; }
                    if (on < 0) on = Math.max(t,start);
                    break;
                case UsageEvents.Event.SCREEN_NON_INTERACTIVE:
                case UsageEvents.Event.DEVICE_SHUTDOWN:
                case UsageEvents.Event.DEVICE_STARTUP:
                    if (t >= start && on >= 0) { duration += t-on; seen = true; }
                    on = -1;
            }
        }
        if (on >= 0) duration += end-on;
        if (!seen) { summary.setText("No usable screen events for yesterday."); return; }
        int battery = getSystemService(BatteryManager.class).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        long minutes = duration/60000;
        report = date+","+minutes+","+count+","+battery;
        summary.setText(date+"\nScreen on ≈ "+minutes/60+"h "+minutes%60+"m\nScreen activations · "+count+"\nBattery now · "+battery+"%");
        save.setEnabled(true);
    }

    void export(boolean test) {
        char[] pass = password.getText().toString().toCharArray();
        if (!String.valueOf(pass).matches("[ -~]{12,128}")) {
            status.setText("Use 12–128 English letters, digits, spaces or ASCII symbols.");
            return;
        }
        password.setText("");
        save.setEnabled(false);
        status.setText("Encrypting…");
        String snapshot = test ? "SYNC-CHECK" : report;
        new Thread(() -> {
            try {
                byte[] data = Seal.encrypt(snapshot, pass);
                runOnUiThread(() -> {
                    if (isDestroyed() || isFinishing()) return;
                    pending = data;
                    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream")
                        .putExtra(Intent.EXTRA_TITLE,"LiveOn-"+snapshot.substring(0,10)+".liveon"),1);
                });
            } catch (Exception e) {
                runOnUiThread(() -> { status.setText("Encryption failed."); save.setEnabled(report != null); });
            } finally { Arrays.fill(pass,'\0'); }
        }).start();
    }

    protected void onActivityResult(int request,int result,Intent intent) {
        super.onActivityResult(request,result,intent);
        byte[] data = pending;
        pending = null;
        if (result != RESULT_OK || data == null) { status.setText("Nothing saved. Try again."); return; }
        new Thread(() -> {
            try {
                try (OutputStream out = getContentResolver().openOutputStream(intent.getData())) {
                    out.write(data);
                }
                runOnUiThread(() -> status.setText("Encrypted report saved."));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Could not save. Try another folder."));
            }
        }).start();
    }
}
