# Study Hub

Platform latihan soal, worksheet interaktif, dan simulasi ujian berbasis web untuk mahasiswa — mendukung multi-user dengan isolasi data per akun, rendering rumus matematika (KaTeX), diagram (Mermaid / grafik), autosave real-time, serta manajemen mata kuliah fleksibel.

## Fitur Utama

- **Autentikasi Multi-User (JWT + BCrypt)**: Registrasi dengan username unik, login/logout, dan isolasi penuh seluruh paket soal, progres, serta riwayat pengerjaan per pengguna. Akun baru otomatis mendapatkan bank soal bawaan (KASDAD, JARKOMDAT, ANAPERANCIS).
- **Mode Pengerjaan Fokus**: Tampilan distraksi-minimal dengan timer ujian (termasuk pause/resume & auto-submit saat waktu habis), navigator soal, flag/penanda, coretan (scratchpad), kalkulator, serta lembar rumus open-book.
- **Beragam Tipe Soal**: Pilihan Ganda (`multiple_choice`), Benar/Salah dengan alasan wajib (`true_false`), Esai (`essay`), dan Worksheet / Isian Multi-Kolom (`fill_in_group`) lengkap dengan penilaian otomatis & review pembahasan.
- **Kontinuitas & Reset Sesi**: Autosave otomatis ke server + cadangan lokal, deteksi konflik multi-tab, tombol **Lanjutkan Terakhir**, serta **Reset Sesi** untuk mengulang sesi yang sedang berjalan.
- **Manajemen Mata Kuliah (Tanpa Hapus Permanen)**: Tambah, edit, atau nonaktifkan mata kuliah lewat menu **Pengaturan** — mata kuliah nonaktif disembunyikan dari sidebar namun seluruh paket dan riwayatnya tetap tersimpan aman.
- **Import / Export Paket Soal**: Mendukung impor dan ekspor paket soal dalam format JSON tervalidasi.

## Tech Stack

| Layer | Teknologi |
| --- | --- |
| **Frontend** | Vue 3.5, Vite 8, TypeScript, Pinia, Vue Router, Axios, KaTeX, Mermaid, Chart.js, Zod |
| **Backend** | Java 25, Spring Boot 4.1.1, Gradle 9, Spring Data JPA, Spring Security Crypto (BCrypt), JWT (HMAC-SHA256) |
| **Database** | PostgreSQL 18 (Docker untuk lokal / Azure Database for PostgreSQL untuk produksi) |

## Struktur Repositori

```text
studyhub-app/
├── backend/                # Spring Boot REST API + bank soal seed (packages.json & aset gambar)
│   ├── src/main/java/
│   ├── src/main/resources/
│   ├── .env.example
│   └── build.gradle
├── frontend/               # Vue 3 + Vite SPA
│   ├── src/
│   ├── .env.example
│   ├── nginx.conf          # Konfigurasi reverse proxy / SPA fallback untuk produksi
│   └── package.json
├── infra/                  # Docker Compose untuk PostgreSQL lokal
│   ├── .env.example
│   └── docker-compose.yml
├── .gitignore
└── README.md
```

## Menjalankan Secara Lokal

### Prasyarat

- **Docker Desktop** (untuk PostgreSQL lokal)
- **JDK 25**
- **Node.js 20.19+ atau 22.12+**

### 1. Siapkan File Environment

Salin template `.env.example` di masing-masing folder:

```bash
cp infra/.env.example infra/.env
cp backend/.env.example backend/.env
cp frontend/.env.example frontend/.env
```

*(Di PowerShell Windows, gunakan `Copy-Item` atau buat file `.env` sesuai nilai pada `.env.example`.)*

### 2. Jalankan Database PostgreSQL

```bash
cd infra
docker compose up -d
```

Database akan aktif di `localhost:5440` (`studyhub_db`).

### 3. Jalankan Backend (Spring Boot)

```bash
cd backend
./gradlew bootRun
```

Di Windows PowerShell:

```powershell
cd backend
.\gradlew.bat bootRun
```

Backend berjalan di `http://localhost:8080` (health check: `GET /actuator/health`).

### 4. Jalankan Frontend (Vite)

```bash
cd frontend
npm install
npm run dev
```

Frontend berjalan di `http://localhost:5173` dengan proxy otomatis `/api` ke `http://localhost:8080`.

## Ringkasan Environment Variables

### Backend (`backend/.env`)

| Variabel | Default Lokal | Keterangan |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Port HTTP Spring Boot |
| `DB_URL` | `jdbc:postgresql://localhost:5440/studyhub_db` | JDBC URL PostgreSQL |
| `DB_USERNAME` | `postgres` | Username database |
| `DB_PASSWORD` | `postgres` | Password database |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | `update` | Mode DDL Hibernate (`update` / `validate`) |
| `ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Daftar origin frontend yang diizinkan CORS (pisahkan koma) |
| `JWT_SECRET` | *(wajib diganti di produksi)* | Secret HMAC-SHA256 minimal 32 karakter acak |
| `JWT_EXPIRATION_DAYS` | `30` | Masa berlaku token JWT (hari) |

### Frontend (`frontend/.env`)

| Variabel | Default Lokal | Keterangan |
| --- | --- | --- |
| `VITE_API_URL` | *(kosong)* | Kosongkan saat dev lokal agar memakai Vite proxy; isi URL backend penuh saat build produksi |

### Infra (`infra/.env`)

| Variabel | Default Lokal | Keterangan |
| --- | --- | --- |
| `POSTGRES_USER` | `postgres` | Username container PostgreSQL |
| `POSTGRES_PASSWORD` | `postgres` | Password container PostgreSQL |
| `POSTGRES_DB` | `studyhub_db` | Nama database |
| `STUDYHUB_DB_PORT` | `5440` | Port host yang dipetakan ke port `5432` container |

## Panduan Singkat Deploy ke Azure

1. **Database**: Buat **Azure Database for PostgreSQL Flexible Server**, buat database `studyhub_db`, dan aktifkan SSL (`?sslmode=require` pada `DB_URL`).
2. **Backend**: Build JAR dengan `./gradlew bootJar` (output: `backend/build/libs/study-hub.jar`) lalu deploy ke **Azure App Service (Java 25)** atau **Azure Container Apps**. Set seluruh environment variable backend (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` acak ≥ 32 karakter, serta `ALLOWED_ORIGINS` ke domain frontend).
3. **Frontend**: Set `VITE_API_URL=https://<backend-anda>.azurewebsites.net`, jalankan `npm run build`, dan deploy folder `frontend/dist` ke **Azure Static Web Apps** (dengan fallback route ke `/index.html` untuk Vue Router history mode).

## Perintah Bermanfaat

```bash
# Backend: kompilasi & build JAR produksi
cd backend && ./gradlew bootJar

# Frontend: lint, type-check, & build produksi
cd frontend && npm run lint && npm run build
```
