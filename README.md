# CampusAccess — Smart Campus Gate Security & Outpass Management System

[![Spring Boot](https://img.shields.io/badge/Backend-Spring%20Boot%203.3-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Java](https://img.shields.io/badge/Java-17-orange.svg)](https://adoptium.net/)
[![React](https://img.shields.io/badge/Frontend-React%2019%20%2B%20Vite-blue.svg)](https://react.dev/)
[![MySQL](https://img.shields.io/badge/Database-MySQL%208%2B-blue.svg)](https://www.mysql.com/)
[![Face Service](https://img.shields.io/badge/Face%20Service-FastAPI%20(Optional)-teal.svg)](https://fastapi.tiangolo.com/)

**CampusAccess** is an integrated digital campus security, visitor management, student outpass, faculty break-pass, vehicle log, and guard duty terminal platform designed for PICT and portable across any developer workstation.

---

## Table of Contents
1. [Project Overview](#1-project-overview)
2. [Prerequisites & Required Software](#2-prerequisites--required-software)
3. [Java & Maven Setup](#3-java--maven-setup)
4. [Node.js & Frontend Setup](#4-nodejs--frontend-setup)
5. [MySQL Installation & Database Setup](#5-mysql-installation--database-setup)
6. [Database Initialization & Migrations](#6-database-initialization--migrations)
7. [Environment Variable Configuration](#7-environment-variable-configuration)
8. [Backend Startup Commands](#8-backend-startup-commands)
9. [Frontend Startup Commands](#9-frontend-startup-commands)
10. [Optional Face Recognition Service](#10-optional-face-recognition-service)
11. [Application URLs & Ports](#11-application-urls--ports)
12. [Default Accounts & Registration Workflows](#12-default-accounts--registration-workflows)
13. [Common Errors & Troubleshooting](#13-common-errors--troubleshooting)
14. [Fresh-Clone End-to-End Quickstart (Windows)](#14-fresh-clone-end-to-end-quickstart-windows)

---

## 1. Project Overview

CampusAccess consists of three independently runnable services plus MySQL:
- **`backend/`** — Spring Boot `3.3.2` (Java `17`) REST API with Spring Security JWT authentication, Flyway migrations (`V1`–`V15`), student/faculty dataset loaders, visitor QR token & PDF/CSV reporting, and student/hostel/faculty outpass workflows.
- **`frontend/`** — React + TypeScript + Vite (`6.x`) SPA serving dedicated portals and dashboards for **Students**, **Faculty/Teachers**, **Hostel Wardens**, **Security Guards/Officers**, **Visitors**, and **Admins**.
- **`face-service/`** — Optional Python FastAPI microservice for webcam face matching and visitor recognition.
- **Database** — **MySQL 8.0+** (`acampusaccessdb`) for persistent storage, plus an optional in-memory **`h2`** profile (`MODE=MySQL`) for zero-database local testing.

---

## 2. Prerequisites & Required Software

Install the following tools on your Windows/macOS/Linux machine before setup:
- **Git** (`git --version`)
- **Java Development Kit (JDK) 17** (`java -version` -> `17.x`)
- **Apache Maven 3.9+** (`mvn -version`)
- **Node.js 18+ or 20+ LTS** with **npm 9+** (`node -v`, `npm -v`)
- **MySQL Server 8.0+** (`mysql --version`) — *or run MySQL via Docker / use `SPRING_PROFILES_ACTIVE=h2` for quick testing*
- **Python 3.10+** (only required if running the optional `face-service` locally)

---

## 3. Java & Maven Setup

1. Install **Eclipse Temurin JDK 17** (or Oracle JDK 17).
2. Set `JAVA_HOME` in System Environment Variables (for Windows, e.g. `C:\Program Files\Eclipse Adoptium\jdk-17...`) and add `%JAVA_HOME%\bin` to `Path`.
3. Install **Maven 3.9+**, add its `bin` folder to `Path`, and verify:
   ```powershell
   java -version
   mvn -version
   ```
4. Pre-compile & verify backend dependencies:
   ```powershell
   cd backend
   mvn clean compile
   ```

---

## 4. Node.js & Frontend Setup

1. Install **Node.js LTS** (`v18+` or `v20+`).
2. Install frontend packages:
   ```powershell
   cd frontend
   npm install
   ```
3. Optional: copy `frontend/.env.example` to `frontend/.env` if your backend runs on a custom host or port instead of the Vite proxy (`/api/v1` -> `http://localhost:8080`).

---

## 5. MySQL Installation & Database Setup

1. Install **MySQL Community Server 8.x** (and MySQL Workbench or CLI).
2. Start the MySQL Windows service (`services.msc` -> `MySQL80` -> Start).
3. Log in to MySQL as `root` and create the database (and optionally a dedicated application user):
   ```sql
   CREATE DATABASE IF NOT EXISTS acampusaccessdb
     CHARACTER SET utf8mb4
     COLLATE utf8mb4_unicode_ci;

   -- Optional dedicated user (or use root with your local password in .env)
   CREATE USER IF NOT EXISTS 'campusaccess_user'@'localhost' IDENTIFIED BY 'YourStrongPassword123!';
   GRANT ALL PRIVILEGES ON acampusaccessdb.* TO 'campusaccess_user'@'localhost';
   FLUSH PRIVILEGES;
   ```
   > Never commit real database passwords into Git. Store them in your local `.env` file or shell environment variables.

---

## 6. Database Initialization & Migrations

CampusAccess supports three backend database initialization modes:

| Spring Profile | Database | Schema Management | Best Used For |
| :--- | :--- | :--- | :--- |
| **`local`** (default) | MySQL (`acampusaccessdb`) | Hibernate `ddl-auto: update` (`flyway.enabled: false`) | Everyday local development with MySQL |
| **`dev`** | MySQL (`acampusaccessdb`) | **Flyway migrations `V1`–`V15`** + Hibernate `ddl-auto: validate` | Clean schema verification from an empty DB |
| **`prod`** | MySQL | **Flyway migrations `V1`–`V15`** + `ddl-auto: none` (fail-fast env vars) | Production deployment |
| **`h2`** | H2 In-Memory (`MODE=MySQL`) | Hibernate `ddl-auto: update` (`flyway.enabled: false`) | Quick standalone run without MySQL installed |

### Automatic Seeded Data on Startup
- **Authorized Student & Faculty Datasets** (`backend/src/main/resources/data/`):
  - `authorized_students.json` seeds the campus student registry automatically (`Order(1)`).
  - `PICT Staff List for Visitors Management Project.xlsx` and `authorized_faculty.json` seed faculty/staff records automatically (`Order(11)` / `Order(12)`).
- **Default Gates & Dev Accounts** (`DataInitializer`, active whenever profile is `!prod`):
  - Seeds 3 gates (`Gate 1 - Main Entrance`, `Gate 2 - Hostel Entrance`, `Gate 3 - Rear Entrance`) and development accounts.

---

## 7. Environment Variable Configuration

1. From the repository root, copy `.env.example` to `.env`:
   ```powershell
   Copy-Item .env.example .env
   ```
2. Edit `.env` with your local values:
   - `DB_HOST=localhost`, `DB_PORT=3306`, `DB_NAME=acampusaccessdb`
   - `DB_USER=root` (or `campusaccess_user`), `DB_PASSWORD=<your_mysql_password>`
   - `JWT_SECRET=<random-64-char-hex-string>`
   - `CORS_ALLOWED_ORIGINS=http://localhost:3002,http://localhost:5173`
   - `SPRING_PROFILES_ACTIVE=local` (or `dev` for Flyway validation on empty MySQL DB)
   - Optional SMTP: `MAIL_USERNAME` / `MAIL_PASSWORD` (leave blank to disable outbound email alerts locally).

### Changing Frontend API Base URL (Multi-PC / LAN Setup)
- By default, `frontend/vite.config.ts` proxies `/api`, `/uploads`, and `/visitor-photos` to `http://localhost:8080`, so `VITE_API_BASE_URL=/api/v1` works automatically on any developer PC running both servers locally.
- To host the frontend on another machine or connect directly to a remote backend, copy `frontend/.env.example` to `frontend/.env` and set:
  ```env
  VITE_API_BASE_URL=http://<BACKEND_HOST_OR_IP>:8080/api/v1
  ```
  Remember to add the frontend origin (e.g. `http://192.168.1.50:3002`) to backend `CORS_ALLOWED_ORIGINS`.

---

## 8. Backend Startup Commands

### Option A — Windows PowerShell with Local MySQL
```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE = "local"
$env:DB_HOST = "localhost"
$env:DB_PORT = "3306"
$env:DB_NAME = "acampusaccessdb"
$env:DB_USER = "root"
$env:DB_PASSWORD = "your_mysql_password"
$env:JWT_SECRET = "change-this-to-a-strong-256-bit-secret-key-for-local-testing"
mvn spring-boot:run
```
Use `$env:SPRING_PROFILES_ACTIVE = "dev"` on a fresh empty MySQL database to apply Flyway migrations `V1`–`V15`.

### Option B — Windows Quick Start Without MySQL (`h2` Profile)
```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE = "h2"
mvn spring-boot:run
```

### Option C — Docker Compose (MySQL + Backend + Frontend + Face Service)
Ensure `.env` exists at the repository root with `DB_PASSWORD` and `JWT_SECRET` configured, then run:
```powershell
docker compose up --build -d
```

---

## 9. Frontend Startup Commands

```powershell
cd frontend
npm install
npm run dev
```
Production build check:
```powershell
cd frontend
npm run build
```

---

## 10. Optional Face Recognition Service

```powershell
cd face-service
pip install -r requirements.txt
python -m uvicorn app:app --host 0.0.0.0 --port 8001
```
> Note: Face vector extraction requires `face-service/models/mobilefacenet.onnx`. Without that ONNX model file, `/face-id/enroll` and `/face-id/recognize` return graceful un-enrolled responses (`enrolled: false` / `recognized: false`) while manual visitor registration, mobile lookup, and QR/digital token workflows continue working normally.

---

## 11. Application URLs & Ports

| Service | Default URL | Notes |
| :--- | :--- | :--- |
| **Frontend Web App** | `http://localhost:3002` | Configured in `frontend/vite.config.ts` |
| **Visitor Portal** | `http://localhost:3002/visitor` | Self-service visitor digital token registration |
| **Student Portal** | `http://localhost:3002/student/login` | Student login & self-registration |
| **Faculty Portal** | `http://localhost:3002/faculty/login` | Teaching & non-teaching staff portal |
| **Staff / Guard / Admin Login** | `http://localhost:3002/login` | Admin, Guard, Security Officer & Hostel Warden |
| **Backend REST API** | `http://localhost:8080/api/v1` | Health check: `http://localhost:8080/api/v1/health` |
| **Swagger UI** | `http://localhost:8080/swagger-ui` | Disabled in `prod` profile |
| **H2 Console** (`h2` profile only) | `http://localhost:8080/h2-console` | JDBC URL: `jdbc:h2:mem:acampusaccessdb` |
| **Face Service** | `http://localhost:8001` | FastAPI health: `http://localhost:8001/health` |

---

## 12. Default Accounts & Registration Workflows

### Seeded Non-Production Accounts (`DataInitializer`, `@Profile("!prod")`)
| Role | Username | Default Password | Portal URL |
| :--- | :--- | :--- | :--- |
| **System Admin** | `admin` | `ChangeMe@123` | `/login` (Select **Administrator**) |
| **Security Guard** | `guard1` / `Guard001` | `Guard123!` | `/login` (Select **Security Guard**) |
| **Security Guard** | `guard1@123` | `Guard123_` | `/login` (Select **Security Guard**) |
| **Hostel Warden** | `warden1` | `Warden123!` | `/login` (Select **Hostel Warden**) |
| **Student** | `student1` | `Student123!` | `/student/login` |

> **Security Note:** Change seeded passwords immediately after first login or create dedicated accounts via **Admin -> Users**. No default accounts are created under `--spring.profiles.active=prod`.

### Self-Registration Flows
1. **Student Self-Registration (`/student/login` -> Create account)**:
   - Verifies Enrollment/PRN/Student ID against the loaded `authorized_students` table.
   - Student sets their own password during registration and logs in directly via `/student/login`.
2. **Faculty / Staff Self-Registration (`/faculty/login` -> Create account)**:
   - Verifies Employee Number (`empNo`) against `authorized_faculty` (seeded from `PICT Staff List for Visitors Management Project.xlsx` & `authorized_faculty.json`).
   - Registered faculty can generate lunch/tea/official break outpasses immediately without guard exit confirmation; guards confirm **re-entry only**.
3. **Visitor Registration (`/visitor` or Guard Terminal)**:
   - Visitors can self-register at `/visitor` to receive a pending digital token awaiting faculty approval, or check in at the Gate Terminal (`Guard Dashboard`). Lookup by mobile number is restricted to Guard/Admin portals.

---

## 13. Common Errors & Troubleshooting

| Error | Cause | Resolution |
| :--- | :--- | :--- |
| `Access denied for user 'root'@'localhost'` | Wrong `DB_PASSWORD` / `SPRING_DATASOURCE_PASSWORD` | Verify your MySQL password in `.env` or shell environment before starting Maven |
| `Unknown database 'acampusaccessdb'` | Database not created yet | Run `CREATE DATABASE acampusaccessdb;` in MySQL CLI / Workbench |
| `JWT_SECRET` placeholder / bean creation failure (`dev`/`prod`) | Missing `JWT_SECRET` env var | Export `JWT_SECRET` (at least 32+ characters) before launching backend |
| Port `8080`, `3002`, or `8001` already in use | Previous terminal process still listening | Stop the existing process (`Get-NetTCPConnection -LocalPort 8080`) or change `SERVER_PORT` |
| Frontend `401` / CORS errors from another PC | Frontend IP/port missing in `CORS_ALLOWED_ORIGINS` | Add `http://<your-ip>:3002` to backend `CORS_ALLOWED_ORIGINS` and set `VITE_API_BASE_URL` in `frontend/.env` |
| Face recognition returns `enrolled: false` | `mobilefacenet.onnx` absent in `face-service/models/` | Normal fallback when ONNX model isn't installed; use manual / mobile lookup or QR tokens |

---

## 14. Fresh-Clone End-to-End Quickstart (Windows)

```powershell
# 1. Clone and check out branch
git clone https://github.com/Kshitijkolekar555/CampusAccess.git
cd CampusAccess
git checkout campusaccess-complete-integration

# 2. Configure MySQL database (run inside MySQL client)
# CREATE DATABASE IF NOT EXISTS acampusaccessdb CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

# 3. Copy env template & fill in DB_PASSWORD and JWT_SECRET
Copy-Item .env.example .env

# 4. Start Backend (Terminal 1)
cd backend
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_USER = "root"
$env:DB_PASSWORD = "<your_mysql_password>"
$env:JWT_SECRET = "<your-64-char-hex-secret>"
mvn spring-boot:run

# 5. Start Frontend (Terminal 2)
cd frontend
npm install
npm run dev

# 6. Open http://localhost:3002 in your browser
```
