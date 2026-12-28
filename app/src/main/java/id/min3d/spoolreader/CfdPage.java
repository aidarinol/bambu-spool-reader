package id.min3d.spoolreader;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static id.min3d.spoolreader.MainActivity.ACCENT;
import static id.min3d.spoolreader.MainActivity.ERR;
import static id.min3d.spoolreader.MainActivity.FG;
import static id.min3d.spoolreader.MainActivity.MUTED;
import static id.min3d.spoolreader.MainActivity.WARN;

/** "CFD" tab: Sunday packing checklist + revenue per CFD day. Data stays on the phone (backup = CSV file). */
final class CfdPage {

    private final MainActivity a;
    private final SharedPreferences prefs;
    private CfdBook book;

    private LinearLayout checklistBox, historyBox;
    private String checklistDate = "";
    private TextView progress;

    private String formDate;
    private Button dateButton;
    private TextView dateNote, sisaView;
    private EditText revenueIn, lokasiIn, gajiIn;

    CfdPage(MainActivity a) {
        this.a = a;
        prefs = a.getSharedPreferences("cfd", Context.MODE_PRIVATE);
        String csv = prefs.getString("book", "");
        book = csv.isEmpty() ? new CfdBook() : CfdBook.fromCsv(csv);
    }

    // ---------------- page ----------------

    void show(LinearLayout content) {
        content.removeAllViews();
        checklistBox = vertical();
        content.addView(checklistBox);
        renderChecklist();
        content.addView(form(), top(20));
        historyBox = vertical();
        content.addView(historyBox, top(20));
        renderHistory();
    }

    /** The app can stay open overnight: start the next Sunday with a clean list. */
    void onResume() {
        if (checklistBox != null && !checklistDate.equals(CfdBook.nextSunday(Calendar.getInstance()))) renderChecklist();
    }

    // ---------------- checklist ----------------

    private List<String> items() {
        String s = prefs.getString("items", null);
        if (s == null) return CfdBook.defaultItems();
        return s.isEmpty() ? new ArrayList<String>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    private void saveItems(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(sb.length() > 0 ? "\n" : "").append(s);
        prefs.edit().putString("items", sb.toString()).apply();
    }

    /** Ticks belong to one Sunday; ticks of an older Sunday are ignored, so every week starts empty. */
    private Set<String> ticks() {
        if (!checklistDate.equals(prefs.getString("tick_date", ""))) return new HashSet<>();
        return new HashSet<>(prefs.getStringSet("ticks", new HashSet<String>()));
    }

    private void saveTicks(Set<String> t) {
        prefs.edit().putString("tick_date", checklistDate).putStringSet("ticks", t).apply();
    }

    private void renderChecklist() {
        checklistDate = CfdBook.nextSunday(Calendar.getInstance());
        checklistBox.removeAllViews();
        checklistBox.addView(a.text("Checklist CFD", 24, FG, true));
        TextView d = a.text(CfdBook.label(checklistDate) + " · otomatis kosong lagi tiap minggu", 14, MUTED, false);
        checklistBox.addView(d, top(2));
        progress = a.text("", 16, MUTED, true);
        checklistBox.addView(progress, top(8));

        LinearLayout card = a.card();
        Set<String> t = ticks();
        for (final String item : items()) {
            final CheckBox c = new CheckBox(a);
            c.setText(item);
            c.setTextSize(17);
            c.setMinHeight(a.dp(48));
            c.setPadding(a.dp(8), 0, 0, 0);
            c.setChecked(t.contains(item));
            c.setTextColor(c.isChecked() ? MUTED : FG);
            c.setOnCheckedChangeListener((v, on) -> {
                Set<String> now = ticks();
                if (on) now.add(item);
                else now.remove(item);
                saveTicks(now);
                c.setTextColor(on ? MUTED : FG);
                updateProgress();
            });
            c.setOnLongClickListener(v -> {
                confirm("Hapus \"" + item + "\"?", "Barang ini dihapus dari checklist untuk seterusnya.", "Hapus", () -> {
                    List<String> l = items();
                    l.remove(item);
                    saveItems(l);
                    renderChecklist();
                });
                return true;
            });
            card.addView(c, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        checklistBox.addView(card, top(8));

        LinearLayout r = new LinearLayout(a);
        Button add = a.button("+ Tambah barang", false);
        Button clear = a.button("Kosongkan centang", false);
        r.addView(add, a.halfLeft());
        r.addView(clear, a.half());
        checklistBox.addView(r, top(8));
        checklistBox.addView(a.text("Tekan lama sebuah barang untuk menghapusnya.", 12, MUTED, false), top(6));
        add.setOnClickListener(v -> askNewItem());
        clear.setOnClickListener(v -> confirm("Kosongkan semua centang?", "Daftar barang tidak berubah.", "Kosongkan", () -> {
            saveTicks(new HashSet<String>());
            renderChecklist();
        }));
        updateProgress();
    }

    private void updateProgress() {
        List<String> l = items();
        Set<String> t = ticks();
        int n = 0;
        for (String s : l) if (t.contains(s)) n++;
        boolean done = n == l.size() && n > 0;
        progress.setText(done ? "✓ Semua " + n + " barang siap" : n + " dari " + l.size() + " siap · " + (l.size() - n) + " belum");
        progress.setTextColor(done ? ACCENT : WARN);
    }

    private void askNewItem() {
        final EditText in = new EditText(a);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        LinearLayout wrap = new LinearLayout(a);
        wrap.setPadding(a.dp(20), a.dp(8), a.dp(20), 0);
        wrap.addView(in, wide());
        dialog().setTitle("Tambah barang").setView(wrap)
                .setPositiveButton("Tambah", (dlg, w) -> {
                    String s = in.getText().toString().replace('\n', ' ').trim();
                    List<String> l = items();
                    if (s.isEmpty()) return;
                    if (l.contains(s)) {
                        toast("Barang itu sudah ada di daftar.");
                        return;
                    }
                    l.add(s);
                    saveItems(l);
                    renderChecklist();
                })
                .setNegativeButton("Batal", null).show();
    }

    // ---------------- revenue form ----------------

    private LinearLayout form() {
        LinearLayout box = vertical();
        box.addView(a.text("Revenue CFD", 24, FG, true));
        LinearLayout card = a.card();
        card.addView(a.text("Tanggal", 14, MUTED, true));
        dateButton = a.button("", false);
        card.addView(dateButton, top(4));
        dateNote = a.text("", 12, WARN, false);
        card.addView(dateNote);
        revenueIn = money(card, "Revenue (Rp)");
        lokasiIn = money(card, "Cost lokasi (Rp)");
        gajiIn = money(card, "Cost gaji (Rp)");
        sisaView = a.text("", 16, MUTED, true);
        card.addView(sisaView, top(12));
        Button save = a.button("Simpan", true);
        card.addView(save, top(12));
        box.addView(card, top(8));

        dateButton.setOnClickListener(v -> {
            Calendar c = CfdBook.parse(formDate);
            new DatePickerDialog(a, android.R.style.Theme_Material_Dialog_Alert,
                    (p, y, m, d) -> setDate(CfdBook.iso(CfdBook.day(y, m, d))),
                    c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        save.setOnClickListener(v -> save());
        setDate(CfdBook.lastSunday(Calendar.getInstance()));
        updateSisa();
        return box;
    }

    private void setDate(String d) {
        formDate = d;
        dateButton.setText(CfdBook.label(d));
        String note = "";
        if (!CfdBook.isSunday(d)) note = "Tanggal ini bukan hari Minggu.";
        if (book.get(d) != null) note += (note.isEmpty() ? "" : " ") + "Tanggal ini sudah ada datanya; menyimpan akan menggantinya.";
        dateNote.setText(note);
        dateNote.setVisibility(note.isEmpty() ? TextView.GONE : TextView.VISIBLE);
    }

    private EditText money(LinearLayout card, String label) {
        card.addView(a.text(label, 14, MUTED, true), top(12));
        final EditText in = new EditText(a);
        in.setInputType(InputType.TYPE_CLASS_NUMBER);
        in.setSingleLine(true);
        in.setTextColor(FG);
        in.setTextSize(20);
        in.setHint("0");
        in.setHintTextColor(MUTED);
        card.addView(in, wide());
        in.addTextChangedListener(new TextWatcher() {
            private boolean busy;

            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (busy) return;
                busy = true;
                String digits = s.toString().replaceAll("[^0-9]", "");
                if (digits.length() > 12) digits = digits.substring(0, 12);
                String nice = digits.isEmpty() ? "" : CfdBook.dots(Long.parseLong(digits));
                if (!nice.equals(s.toString())) {
                    in.setText(nice); // setText, not replace: a number field filters out the dots
                    in.setSelection(in.length());
                }
                busy = false;
                updateSisa();
            }
        });
        return in;
    }

    private static Long value(EditText e) {
        return CfdBook.parseRp(e.getText().toString());
    }

    private void updateSisa() {
        if (sisaView == null) return;
        Long r = value(revenueIn), l = value(lokasiIn), g = value(gajiIn);
        long s = (r == null ? 0 : r) - (l == null ? 0 : l) - (g == null ? 0 : g);
        sisaView.setText("Sisa: " + CfdBook.rp(s) + " (belum dikurangi HPP produk)");
        sisaView.setTextColor(s < 0 ? ERR : ACCENT);
    }

    private void save() {
        Long r = value(revenueIn), l = value(lokasiIn), g = value(gajiIn);
        if (r == null || l == null || g == null) {
            toast("Isi ketiga angka. Tulis 0 kalau memang tidak ada biaya.");
            return;
        }
        final CfdBook.Entry e = new CfdBook.Entry(formDate, r, l, g);
        CfdBook.Entry old = book.get(formDate);
        if (old == null) store(e);
        else confirm("Ganti data " + CfdBook.label(formDate) + "?",
                "Data lama: revenue " + CfdBook.rp(old.revenue) + ", lokasi " + CfdBook.rp(old.lokasi) + ", gaji " + CfdBook.rp(old.gaji) + ".",
                "Ganti", () -> store(e));
    }

    private void store(CfdBook.Entry e) {
        book.put(e);
        saveBook();
        revenueIn.setText("");
        lokasiIn.setText("");
        gajiIn.setText("");
        a.hideKeyboard(revenueIn);
        setDate(formDate);
        renderHistory();
        toast("Tersimpan: " + CfdBook.label(e.date));
    }

    private void saveBook() {
        prefs.edit().putString("book", book.toCsv()).apply();
    }

    // ---------------- history ----------------

    private void renderHistory() {
        historyBox.removeAllViews();
        historyBox.addView(a.text("Riwayat", 24, FG, true));
        if (book.size() == 0) {
            historyBox.addView(a.text("Belum ada data CFD.", 14, MUTED, false), top(4));
        } else {
            CfdBook.Entry t = book.total();
            LinearLayout sum = a.card();
            sum.addView(a.text("Total " + book.size() + " kali CFD", 16, FG, true));
            rows(sum, t);
            historyBox.addView(sum, top(8));
            for (final CfdBook.Entry e : book.all()) {
                LinearLayout c = a.card();
                c.addView(a.text(CfdBook.label(e.date), 16, FG, true));
                rows(c, e);
                LinearLayout r = new LinearLayout(a);
                r.setGravity(Gravity.CENTER_VERTICAL);
                Button edit = a.button("Ubah", false);
                Button del = a.button("Hapus", false);
                del.setTextColor(ERR);
                r.addView(edit, a.halfLeft());
                r.addView(del, a.half());
                c.addView(r, top(8));
                edit.setOnClickListener(v -> {
                    setDate(e.date);
                    revenueIn.setText(String.valueOf(e.revenue));
                    lokasiIn.setText(String.valueOf(e.lokasi));
                    gajiIn.setText(String.valueOf(e.gaji));
                    revenueIn.requestFocus(); // scrolls the form into view
                });
                del.setOnClickListener(v -> confirm("Hapus data " + CfdBook.label(e.date) + "?", "Tidak bisa dibatalkan.", "Hapus", () -> {
                    book.remove(e.date);
                    saveBook();
                    setDate(formDate);
                    renderHistory();
                }));
                historyBox.addView(c, top(8));
            }
        }
        LinearLayout r = new LinearLayout(a);
        Button out = a.button("Simpan backup", false);
        Button in = a.button("Muat backup", false);
        r.addView(out, a.halfLeft());
        r.addView(in, a.half());
        historyBox.addView(r, top(12));
        historyBox.addView(a.text("Data revenue hanya ada di HP ini. Simpan backup (CSV, bisa dibuka di Excel) secara rutin.", 12, MUTED, false), top(6));
        out.setOnClickListener(v -> {
            if (book.size() == 0) toast("Belum ada data untuk disimpan.");
            else a.createDocument("text/csv", "Min3D-CFD-Backup-" + CfdBook.iso(Calendar.getInstance()) + ".csv", MainActivity.REQ_SAVE_CFD);
        });
        in.setOnClickListener(v -> a.openCsv(MainActivity.REQ_LOAD_CFD));
    }

    private void rows(LinearLayout c, CfdBook.Entry e) {
        a.row(c, "Revenue", CfdBook.rp(e.revenue));
        a.row(c, "Cost lokasi", CfdBook.rp(e.lokasi));
        a.row(c, "Cost gaji", CfdBook.rp(e.gaji));
        a.row(c, "Sisa (belum HPP)", CfdBook.rp(e.sisa()));
    }

    // ---------------- backup files ----------------

    void writeBackup(Uri uri) {
        try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException("file tidak bisa dibuka");
            out.write(book.toCsv().getBytes(StandardCharsets.UTF_8));
            toast("Backup CFD tersimpan (" + book.size() + " data).");
        } catch (Exception e) {
            toast("Backup gagal: " + e.getMessage());
        }
    }

    void readBackup(Uri uri) {
        final CfdBook b;
        try (InputStream in = a.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("File tidak bisa dibuka.");
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] tmp = new byte[8192];
            for (int n; (n = in.read(tmp)) > 0; ) {
                buf.write(tmp, 0, n);
                if (buf.size() > 1_000_000) throw new IOException("File terlalu besar untuk backup CFD.");
            }
            b = CfdBook.fromCsv(new String(buf.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            dialog().setTitle("Backup tidak bisa dimuat").setMessage(e.getMessage()).setPositiveButton("OK", null).show();
            return;
        }
        confirm("Muat backup ini?", "Berisi " + b.size() + " data CFD. Riwayat di HP ini (" + book.size() + " data) akan diganti.", "Muat", () -> {
            book = b;
            saveBook();
            if (historyBox != null) {
                setDate(formDate);
                renderHistory();
            }
        });
    }

    // ---------------- helpers ----------------

    private AlertDialog.Builder dialog() {
        return new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert);
    }

    private void confirm(String title, String msg, String yes, final Runnable go) {
        dialog().setTitle(title).setMessage(msg).setPositiveButton(yes, (d, w) -> go.run()).setNegativeButton("Batal", null).show();
    }

    private void toast(String s) {
        Toast.makeText(a, s, Toast.LENGTH_LONG).show();
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams wide() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams top(int dp) {
        LinearLayout.LayoutParams lp = wide();
        lp.setMargins(0, a.dp(dp), 0, 0);
        return lp;
    }
}
