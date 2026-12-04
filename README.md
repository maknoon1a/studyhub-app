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
| `RESERVED_USERNAMES` | `omarmaknoon` | Username yang dicadangkan agar tidak bisa didaftarkan publik |
| `OWNER_USERNAME` | `omarmaknoon` | Username pemilik yang otomatis dibuat saat startup jika `OWNER_PASSWORD` diisi |
| `OWNER_PASSWORD` | *(kosong)* | Password awal akun pemilik untuk bootstrap otomatis di DB baru (opsional) |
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

## Panduan Deploy ke Azure VM (Docker Compose + Caddy HTTPS)

Repositori ini sudah dilengkapi stack produksi siap-deploy untuk **Azure Ubuntu 24.04 VM** (mengikuti pola Azure for Students `malaysiawest` + `Standard_B2s_v2`):

- `backend/Dockerfile` — Multi-stage build Java 25 / Spring Boot 4 (`study-hub.jar`, non-root, healthcheck).
- `deploy/Dockerfile.web` + `deploy/Caddyfile` — Build Vue 3 SPA di dalam Docker dan serve lewat **Caddy 2** dengan automatic Let's Encrypt HTTPS + reverse proxy `/api/*` ke backend internal.
- `docker-compose.prod.yml` — Menjalankan `postgres` 18 (internal), `backend` (internal), dan `caddy` (port 80/443 saja) lengkap dengan batas memori dan log rotation.
- `.env.prod.example` — Template environment produksi (`SITE_ADDRESS`, `DB_PASSWORD`, `JWT_SECRET`, `OWNER_USERNAME=omarmaknoon`, `OWNER_PASSWORD`).
- `scripts/backup.sh` — Script backup otomatis harian PostgreSQL terkompresi (retensi 7 hari).
- `deploy/panduan-deploy-azure.html` — Panduan interaktif lengkap dengan tombol copy dari pembuatan SSH key, Azure Cloud Shell VM provisioning, sampai cron backup & update zero-reset.

Ringkasnya di VM Ubuntu:

```bash
cp .env.prod.example .env && chmod 600 .env   # isi SITE_ADDRESS, DB_PASSWORD, OWNER_PASSWORD, JWT_SECRET
docker compose -f docker-compose.prod.yml up -d --build
```

## Perintah Bermanfaat

```bash
# Backend: kompilasi & build JAR produksi
cd backend && ./gradlew bootJar

# Frontend: lint, type-check, & build produksi
cd frontend && npm run lint && npm run build
```
