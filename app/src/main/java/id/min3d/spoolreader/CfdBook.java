package id.min3d.spoolreader;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

/** CFD (Car Free Day) records: one entry per date. Plain Java, no Android classes, so it can be tested on a PC. */
public final class CfdBook {

    static final String CSV_HEADER = "tanggal,revenue,cost_lokasi,cost_gaji,sisa";
    private static final long MAX_RP = 999_999_999_999L;
    private static final String[] DAYS = {"Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"};
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des"};

    public static final class Entry {
        public final String date; // yyyy-MM-dd
        public final long revenue, lokasi, gaji;

        public Entry(String date, long revenue, long lokasi, long gaji) {
            this.date = date;
            this.revenue = revenue;
            this.lokasi = lokasi;
            this.gaji = gaji;
        }

        /** Revenue minus location and wages. Product cost (HPP) is NOT included. */
        public long sisa() {
            return revenue - lokasi - gaji;
        }
    }

    private final TreeMap<String, Entry> map = new TreeMap<>(Collections.reverseOrder());

    public void put(Entry e) {
        map.put(e.date, e);
    }

    public void remove(String date) {
        map.remove(date);
    }

    public Entry get(String date) {
        return map.get(date);
    }

    /** Newest first. */
    public Collection<Entry> all() {
        return map.values();
    }

    public int size() {
        return map.size();
    }

    public Entry total() {
        long r = 0, l = 0, g = 0;
        for (Entry e : map.values()) {
            r += e.revenue;
            l += e.lokasi;
            g += e.gaji;
        }
        return new Entry("", r, l, g);
    }

    // ---------------- CSV (storage + backup) ----------------

    public String toCsv() {
        StringBuilder sb = new StringBuilder(CSV_HEADER).append('\n');
        for (Entry e : map.values())
            sb.append(e.date).append(',').append(e.revenue).append(',').append(e.lokasi).append(',')
                    .append(e.gaji).append(',').append(e.sisa()).append('\n');
        return sb.toString();
    }

    /** All or nothing: any unreadable line fails the whole file, so a load never drops a Sunday silently. */
    public static CfdBook fromCsv(String csv) {
        CfdBook b = new CfdBook();
        String[] lines = csv.replace("\uFEFF", "").split("\\r?\\n");
        if (lines.length == 0 || !lines[0].replace(';', ',').trim().startsWith("tanggal,revenue,cost_lokasi,cost_gaji"))
            throw new IllegalArgumentException("Ini bukan file backup CFD Min3D.");
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].trim().isEmpty()) continue;
            String[] f = lines[i].split("[,;]", -1);
            try {
                String d = f[0].trim();
                if (parse(d) == null || b.get(d) != null) throw new IllegalArgumentException();
                b.put(new Entry(d, amount(f[1]), amount(f[2]), amount(f[3])));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException("Baris " + (i + 1) + " tidak bisa dibaca: " + lines[i]);
            }
        }
        return b;
    }

    private static long amount(String s) {
        long v = Long.parseLong(s.trim());
        if (v < 0 || v > MAX_RP) throw new IllegalArgumentException();
        return v;
    }

    // ---------------- rupiah ----------------

    /** "1.250.000" -> 1250000; null when empty or too large. */
    public static Long parseRp(String s) {
        String d = s.replaceAll("[^0-9]", "");
        if (d.isEmpty() || d.length() > 12) return null;
        return Long.parseLong(d);
    }

    public static String dots(long v) {
        return String.format(Locale.ROOT, "%,d", v).replace(',', '.');
    }

    public static String rp(long v) {
        return (v < 0 ? "−Rp" : "Rp") + dots(Math.abs(v));
    }

    // ---------------- dates ----------------

    /** Strict yyyy-MM-dd at noon; null when invalid. */
    static Calendar parse(String d) {
        if (d == null || !d.matches("\\d{4}-\\d{2}-\\d{2}")) return null;
        Calendar c = day(Integer.parseInt(d.substring(0, 4)), Integer.parseInt(d.substring(5, 7)) - 1,
                Integer.parseInt(d.substring(8)));
        return iso(c).equals(d) ? c : null;
    }

    static Calendar day(int year, int month0, int dayOfMonth) {
        Calendar c = new java.util.GregorianCalendar(year, month0, dayOfMonth, 12, 0, 0);
        c.getTimeInMillis();
        return c;
    }

    static String iso(Calendar c) {
        return String.format(Locale.ROOT, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static boolean isSunday(String d) {
        Calendar c = parse(d);
        return c != null && c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY;
    }

    /** Today when it is Sunday, else the coming Sunday (the one being packed for). */
    static String nextSunday(Calendar now) {
        return shift(now, (8 - now.get(Calendar.DAY_OF_WEEK)) % 7);
    }

    /** Today when it is Sunday, else the Sunday that just passed (the one being recorded). */
    static String lastSunday(Calendar now) {
        return shift(now, 1 - now.get(Calendar.DAY_OF_WEEK));
    }

    private static String shift(Calendar now, int days) {
        Calendar c = day(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
        c.add(Calendar.DAY_OF_MONTH, days);
        return iso(c);
    }

    /** "Minggu, 27 Des 2026" */
    static String label(String d) {
        Calendar c = parse(d);
        if (c == null) return d;
        return DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(Calendar.DAY_OF_MONTH) + " "
                + MONTHS[c.get(Calendar.MONTH)] + " " + c.get(Calendar.YEAR);
    }

    // ---------------- checklist ----------------

    static List<String> defaultItems() {
        List<String> l = new ArrayList<>();
        Collections.addAll(l, "Meja", "Payung", "Kursi", "Keycaps + base", "Clicker switch", "Ganci",
                "Tool box (tang + lem)", "Produk-produk jualan", "Buku kas + pen", "Uang kembalian 5000",
                "Kantong plastik", "QRIS", "Price labeler", "Air minum");
        return l;
    }
}
