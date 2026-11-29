package rental.model;

import java.sql.Date;

public class Sewa {

    private int id;
    private int idUser;
    private int idKendaraan;
    private Date tglMulai;
    private Date tglSelesai;
    private double totalHarga;
    private int statusSewa;   // 0 = aktif, 1 = selesai, 2 = dibatalkan

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getIdUser() { return idUser; }
    public void setIdUser(int idUser) { this.idUser = idUser; }

    public int getIdKendaraan() { return idKendaraan; }
    public void setIdKendaraan(int idKendaraan) { this.idKendaraan = idKendaraan; }

    public Date getTglMulai() { return tglMulai; }
    public void setTglMulai(Date tglMulai) { this.tglMulai = tglMulai; }

    public Date getTglSelesai() { return tglSelesai; }
    public void setTglSelesai(Date tglSelesai) { this.tglSelesai = tglSelesai; }

    public double getTotalHarga() { return totalHarga; }
    public void setTotalHarga(double totalHarga) { this.totalHarga = totalHarga; }

    public int getStatusSewa() { return statusSewa; }
    public void setStatusSewa(int statusSewa) { this.statusSewa = statusSewa; }
}
