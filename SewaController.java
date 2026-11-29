package rental.controller;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import javax.swing.table.DefaultTableModel;

import rental.model.Sewa;

public class SewaController {

    private static final String STATUS_SQL
            = "CASE s.status_sewa WHEN 0 THEN 'Aktif' WHEN 1 THEN 'Selesai' ELSE 'Dibatalkan' END";

    // query untuk sisi admin (ada nama penyewa)
    private static final String ADMIN_SQL
            = "SELECT s.id, u.nama, k.kode_kendaraan, k.merk, s.tgl_mulai, s.tgl_selesai, "
            + "s.total_harga, " + STATUS_SQL + " FROM t_sewa s "
            + "JOIN m_user u ON u.id = s.id_user "
            + "JOIN m_kendaraan k ON k.id = s.id_kendaraan ";

    // query untuk sisi member
    private static final String MEMBER_SQL
            = "SELECT s.id, k.kode_kendaraan, k.merk, s.tgl_mulai, s.tgl_selesai, "
            + "s.total_harga, " + STATUS_SQL + " FROM t_sewa s "
            + "JOIN m_kendaraan k ON k.id = s.id_kendaraan ";

    public SewaController() {
        new Koneksi().config();
    }

    // ===== helper tabel =====
    public DefaultTableModel buatModel(String... kolom) {
        return new DefaultTableModel(kolom, 0) {
            @Override
            public boolean isCellEditable(int r, int c) {
                return false;
            }
        };
    }

    private void isi(DefaultTableModel m, String sql, Object... param) {
        m.setRowCount(0);
        try (PreparedStatement ps = Koneksi.con.prepareStatement(sql)) {
            for (int i = 0; i < param.length; i++) {
                ps.setObject(i + 1, param[i]);
            }
            try (ResultSet r = ps.executeQuery()) {
                int n = r.getMetaData().getColumnCount();
                while (r.next()) {
                    Object[] row = new Object[n];
                    for (int i = 0; i < n; i++) {
                        row[i] = r.getObject(i + 1);
                    }
                    m.addRow(row);
                }
            }
        } catch (Exception e) {
            System.out.println("Query Gagal... " + e);
        }
    }

    // ===== READ =====
    // Pesanan Saya: sewa aktif milik member
    public void pesananSaya(DefaultTableModel m, int idUser) {
        isi(m, MEMBER_SQL + "WHERE s.id_user = ? AND s.status_sewa = 0 AND s.is_active = 0 "
                + "ORDER BY s.tgl_mulai", idUser);
    }

    // Riwayat: semua sewa member (aktif, selesai, dibatalkan)
    public void riwayat(DefaultTableModel m, int idUser) {
        isi(m, MEMBER_SQL + "WHERE s.id_user = ? AND s.is_active = 0 ORDER BY s.id DESC", idUser);
    }

    // Jadwal Sewa (admin): semua transaksi yang belum dihapus
    public void jadwal(DefaultTableModel m) {
        isi(m, ADMIN_SQL + "WHERE s.is_active = 0 ORDER BY s.tgl_mulai DESC");
    }

    // Rekap Sewa (admin): transaksi yang sudah selesai
    public void rekap(DefaultTableModel m) {
        isi(m, ADMIN_SQL + "WHERE s.status_sewa = 1 ORDER BY s.id DESC");
    }

    public double totalPendapatan() {
        double total = 0;
        try (PreparedStatement ps = Koneksi.con.prepareStatement(
                "SELECT COALESCE(SUM(total_harga), 0) FROM t_sewa WHERE status_sewa = 1");
                ResultSet r = ps.executeQuery()) {
            if (r.next()) {
                total = r.getDouble(1);
            }
        } catch (Exception e) {
            System.out.println("Query Gagal... " + e);
        }
        return total;
    }

    // ===== hitung =====
    // hari dihitung inklusif: 1 Des - 1 Des = 1 hari, 1 Des - 3 Des = 3 hari
    public static long hitungHari(LocalDate mulai, LocalDate selesai) {
        return ChronoUnit.DAYS.between(mulai, selesai) + 1;
    }

    public static double hitungTotal(LocalDate mulai, LocalDate selesai, double hargaPerHari) {
        return hitungHari(mulai, selesai) * hargaPerHari;
    }

    // ===== CREATE =====
    // cek bentrok jadwal: ada sewa aktif lain di kendaraan yang sama yang tanggalnya beririsan
    public boolean bentrok(int idKendaraan, Date mulai, Date selesai) {
        boolean ada = true;   // kalau error, anggap bentrok supaya tidak tersimpan
        String sql = "SELECT COUNT(*) FROM t_sewa WHERE id_kendaraan = ? AND status_sewa = 0 "
                + "AND is_active = 0 AND tgl_mulai <= ? AND tgl_selesai >= ?";
        try (PreparedStatement ps = Koneksi.con.prepareStatement(sql)) {
            ps.setInt(1, idKendaraan);
            ps.setDate(2, selesai);
            ps.setDate(3, mulai);
            try (ResultSet r = ps.executeQuery()) {
                if (r.next()) {
                    ada = r.getInt(1) > 0;
                }
            }
        } catch (Exception e) {
            System.out.println("Query Gagal... " + e);
        }
        return ada;
    }

    // INSERT t_sewa + UPDATE m_kendaraan status = 1, dalam satu transaksi
    public boolean sewa(Sewa s) {
        Connection c = Koneksi.con;
        try {
            c.setAutoCommit(false);
            try (PreparedStatement ins = c.prepareStatement(
                    "INSERT INTO t_sewa (id_user, id_kendaraan, tgl_mulai, tgl_selesai, "
                    + "total_harga, status_sewa, is_active) VALUES (?,?,?,?,?,0,0)");
                    PreparedStatement upd = c.prepareStatement(
                            "UPDATE m_kendaraan SET status = 1 WHERE id = ? AND status = 0 AND is_active = 0")) {
                ins.setInt(1, s.getIdUser());
                ins.setInt(2, s.getIdKendaraan());
                ins.setDate(3, s.getTglMulai());
                ins.setDate(4, s.getTglSelesai());
                ins.setDouble(5, s.getTotalHarga());
                ins.executeUpdate();

                upd.setInt(1, s.getIdKendaraan());
                if (upd.executeUpdate() == 0) {   // kendaraan ternyata sudah tidak ready
                    c.rollback();
                    return false;
                }
                c.commit();
                return true;
            }
        } catch (Exception e) {
            System.out.println("Query Gagal... " + e);
            try {
                c.rollback();
            } catch (Exception ex) {
            }
            return false;
        } finally {
            try {
                c.setAutoCommit(true);
            } catch (Exception ex) {
            }
        }
    }

    // ===== UPDATE / DELETE =====
    public boolean selesaikan(int idSewa) {          // pengembalian kendaraan
        return akhiri(idSewa, 1, false);
    }

    public boolean batalkan(int idSewa) {            // dibatalkan member / admin
        return akhiri(idSewa, 2, false);
    }

    public boolean hapusJadwal(int idSewa) {         // soft delete jadwal oleh admin
        return akhiri(idSewa, 2, true);
    }

    /*
     * Mengakhiri sewa aktif: ubah status_sewa dan kembalikan kendaraan jadi ready.
     * hapus = true -> sekaligus is_active = 1 (hilang dari semua daftar).
     * Kalau sewa sudah tidak aktif: hanya boleh di-soft-delete (hapus = true).
     */
    private boolean akhiri(int idSewa, int statusBaru, boolean hapus) {
        Connection c = Koneksi.con;
        try {
            c.setAutoCommit(false);
            int idKend = 0;
            int lama = -1;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT id_kendaraan, status_sewa FROM t_sewa WHERE id = ? AND is_active = 0")) {
                ps.setInt(1, idSewa);
                try (ResultSet r = ps.executeQuery()) {
                    if (!r.next()) {
                        c.rollback();
                        return false;
                    }
                    idKend = r.getInt(1);
                    lama = r.getInt(2);
                }
            }

            if (lama == 0) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE t_sewa SET status_sewa = ?, is_active = ? WHERE id = ?")) {
                    ps.setInt(1, statusBaru);
                    ps.setInt(2, hapus ? 1 : 0);
                    ps.setInt(3, idSewa);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE m_kendaraan SET status = 0 WHERE id = ?")) {
                    ps.setInt(1, idKend);
                    ps.executeUpdate();
                }
            } else if (hapus) {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE t_sewa SET is_active = 1 WHERE id = ?")) {
                    ps.setInt(1, idSewa);
                    ps.executeUpdate();
                }
            } else {
                c.rollback();
                return false;
            }
            c.commit();
            return true;
        } catch (Exception e) {
            System.out.println("Query Gagal... " + e);
            try {
                c.rollback();
            } catch (Exception ex) {
            }
            return false;
        } finally {
            try {
                c.setAutoCommit(true);
            } catch (Exception ex) {
            }
        }
    }
}
