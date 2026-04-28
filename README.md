# 🌌 Universal Login

> A modern, secure, and lightweight Multi-Protocol Authentication Gateway.

---

## 🚀 Overview

Universal Login is a robust monorepo solution designed to handle complex authentication flows with ease. Built with performance and security in mind, it leverages the power of **Micronaut** on the backend and **SolidJS** on the frontend.

---

## 🛠️ Technology Stack

### 🔙 Backend (Micronaut)
- **Framework:** Micronaut 4.6.2 (Java 25)
- **Security:** JWT-based stateless authentication
- **Persistence:** Micronaut Data JDBC
- **Database:** H2 (File-based storage in `.temp/`)
- **Migrations:** Flyway for automated schema management
- **Dependency Management:** Gradle Version Catalog (`libs.versions.toml`)

### 🔜 Frontend (SolidJS)
- **Framework:** SolidJS + SolidStart
- **Routing:** File-based routing with `@solidjs/router`
- **State Management:** Reactive signals and stores
- **Auth Flow:** Secure token storage and protected route guards

---

## 📂 Project Structure

```text
.
├── backend/            # Micronaut Application
│   ├── src/            # Source code (Java)
│   ├── gradle/         # Gradle version catalog
│   └── .temp/          # Local H2 database storage
├── frontend/           # SolidJS Application
│   └── src/            # Source code (TypeScript/TSX)
└── AGENTS.md           # Documentation for AI Agents
```

---

## 🏁 Getting Started

### 1️⃣ Backend Setup
```bash
cd backend
./gradlew run
```
*The server will start on `http://localhost:8080`.*

### 2️⃣ Frontend Setup
```bash
cd frontend
npm install
npm run dev
```
*The app will be available on `http://localhost:3000`.*

### 🔑 Default Accounts
The system automatically initializes with these dummy accounts for testing:
- **Admin:** `admin / admin`
- **Auditor:** `auditor / auditor`
- **Manager:** `manager / manager`
- **Staff:** `staff / staff`

---

## ✨ Features
- [x] **JWT Authentication:** Secure token-based auth flow.
- [x] **Self-Healing Data:** Auto-initializes dummy records if missing.
- [x] **Persistent Storage:** File-based H2 database for local development.
- [x] **Clean Architecture:** Separated domain, repository, and controller layers.
- [x] **Reactive Frontend:** Lightning-fast UI built with SolidJS.

---

## 🤝 Contributing
Feel free to open issues or submit pull requests to help improve the Universal Login experience!

---

*Made with ❤️ by [ayamdotdev](https://github.com/ayamdotdev)*