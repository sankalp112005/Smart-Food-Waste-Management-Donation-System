# Smart Food Waste Management & Donation System

A full-stack **one-way surplus food rescue and biogas diversion** platform built with **Spring Boot (Java 21)**, **Spring Security (JWT + RBAC)**, **Spring Data JPA (SQL)**, and **React (Vite + Tailwind CSS)**.

---

## Core Capabilities

- **Role-Based Access Control (JWT)**:
  - Three roles (`ADMIN`, `DONOR`, `NGO`) mapped to `ROLE_ADMIN`, `ROLE_DONOR`, and `ROLE_NGO`.
  - **Single Admin Account**: Public signup only allows `DONOR` and `NGO` (`role=ADMIN` is rejected with `403`). One platform admin is seeded on startup via `ADMIN_EMAIL` / `ADMIN_PASSWORD`.
- **One-Way Partial Quantity Flow**:
  - Only **Donors** list surplus food (`totalQuantity`, `remainingQuantity`, `unit`, `expiryTime`).
  - Only **NGOs** claim available donations in full or partial servings inside a `@Transactional` lock (`PESSIMISTIC_WRITE`), updating status to `PARTIALLY_CLAIMED` or `FULLY_CLAIMED`.
- **4-Digit OTP, QR Payload & 10-Minute Pickup Timeout**:
  - Claiming a donation generates a random 4-digit `pickupOtp`, a `qrPayload` (`FOODSHARE:<donationId>:<requestId>:<pickupOtp>`), and a `claimExpiresAt` deadline (`+10 minutes`).
  - A `@Scheduled` job (`30s` interval) expires unverified `ACCEPTED` claims past `claimExpiresAt`, restores `requestedQuantity` back to `remainingQuantity`, and recalculates donation status.
- **Automated Expiry & Biogas Diversion**:
  - Expired `AVAILABLE` / `PARTIALLY_CLAIMED` donations transition automatically to `EXPIRED_FOR_BIOGAS` and can be claimed (`BIOGAS_ASSIGNED`) and marked disposed (`DISPOSED_TO_BIOGAS`) to track `totalBiogasDiverted`.
- **Donor Trust Score & Badges**:
  - Dynamic `0.0–5.0` trust score (default `5.0`) based on completed vs. cancelled/rejected pickups, with badges: `NEW_DONOR`, `VERIFIED_KITCHEN` (`>= 3`), and `TOP_CONTRIBUTOR` (`>= 10`).

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| **Backend** | Java 21, Spring Boot 3.4.4, Spring Web, Spring Data JPA, Spring Security, Bean Validation, JJWT 0.12.6 |
| **Database** | PostgreSQL 16 (Docker/Prod), MySQL Connector/J, H2 (local dev/tests) |
| **Frontend** | React 19, Vite 6, Tailwind CSS v4 (`@tailwindcss/vite`), React Router v7, Axios, `lucide-react`, `qrcode.react` |
| **DevOps** | Multi-stage Docker (`maven:3.9-eclipse-temurin-21` → `eclipse-temurin:21-jre-alpine`), Docker Compose, Vercel / Netlify SPA rewrites |

---

## Project Directory Structure

```text
Smart Food Management System/
├── README.md                                  # Project documentation & architecture guide
├── VERIFICATION_CHECKLIST.md                  # End-to-end smoke & RBAC test checklist
├── docker-compose.yml                         # Local PostgreSQL 16 + Spring Boot backend stack
│
├── backend/
│   ├── Dockerfile                             # Multi-stage Maven build + lightweight JRE 21 image
│   ├── .dockerignore                          # Excludes target/, .mvn/, IDE & env files from Docker context
│   ├── pom.xml                                # Maven dependencies & Java 21 build config
│   └── src/
│       ├── main/
│       │   ├── java/com/smartfood/
│       │   │   ├── SmartFoodApplication.java  # Spring Boot entry point (@EnableScheduling)
│       │   │   ├── config/
│       │   │   │   └── AdminBootstrapConfig.java       # Seeds single ADMIN user on startup
│       │   │   ├── controller/
│       │   │   │   ├── AdminController.java            # /api/admin/** (overview, donors/NGOs/donations CRUD)
│       │   │   │   ├── AuthController.java             # /api/auth/register & /api/auth/login
│       │   │   │   ├── DonationController.java         # /api/donations/** (CRUD, claim, OTP verify, biogas)
│       │   │   │   ├── DonationStatisticsController.java # /api/donations/statistics
│       │   │   │   ├── DonorController.java            # /api/donors, /api/donors/{id}/trust
│       │   │   │   ├── GlobalExceptionHandler.java     # Uniform JSON 400/401/403/404/409 error responses
│       │   │   │   └── NgoController.java              # /api/ngos profile & dashboard endpoints
│       │   │   ├── dto/
│       │   │   │   ├── AdminDonorSummary.java          # Admin donor table projection
│       │   │   │   ├── AdminNgoSummary.java            # Admin NGO table projection
│       │   │   │   ├── AdminOverviewResponse.java      # Stats + donations + requests + biogas overview
│       │   │   │   ├── AuthResponse.java               # JWT + user identity & role payload
│       │   │   │   ├── BiogasDisposalResponse.java     # Biogas assignment/disposal response
│       │   │   │   ├── ClaimDonationRequest.java       # { requestedQuantity }
│       │   │   │   ├── CollectionRequestResponse.java  # Pickup details, OTP, QR payload & claimExpiresAt
│       │   │   │   ├── CreateDonationRequest.java      # New surplus food listing payload
│       │   │   │   ├── DonationResponse.java           # Donation details + computed urgencyLevel
│       │   │   │   ├── DonationStatisticsResponse.java # Aggregate platform metrics
│       │   │   │   ├── DonorProfileRequest.java        # Donor profile upsert payload
│       │   │   │   ├── DonorProfileResponse.java       # Donor profile response
│       │   │   │   ├── DonorTrustResponse.java         # trustScore, completed/cancelled counts, badge
│       │   │   │   ├── LoginRequest.java               # { email, password }
│       │   │   │   ├── NgoProfileRequest.java          # NGO profile upsert payload
│       │   │   │   ├── NgoProfileResponse.java         # NGO profile response
│       │   │   │   ├── RegisterRequest.java            # { name, email, password, role }
│       │   │   │   ├── UpdateDonationStatusRequest.java # Controlled status/request cancellation payload
│       │   │   │   └── VerifyPickupRequest.java        # { otp } (4-digit numeric pattern)
│       │   │   ├── exception/
│       │   │   │   ├── BadRequestException.java        # 400 domain validation exception
│       │   │   │   └── ResourceNotFoundException.java  # 404 entity lookup exception
│       │   │   ├── model/
│       │   │   │   ├── BiogasDisposal.java             # Tracks expired food diverted to biogas
│       │   │   │   ├── CollectionRequest.java          # NGO claim, 4-digit OTP, claimExpiresAt & verifiedAt
│       │   │   │   ├── CollectionRequestStatus.java    # PENDING, ACCEPTED, REJECTED, COLLECTED, CANCELLED, EXPIRED
│       │   │   │   ├── Donation.java                   # Surplus listing with partial-claim domain logic
│       │   │   │   ├── DonationStatus.java             # AVAILABLE, PARTIALLY_CLAIMED, FULLY_CLAIMED, EXPIRED_FOR_BIOGAS, BIOGAS_ASSIGNED, DISPOSED_TO_BIOGAS
│       │   │   │   ├── DonorProfile.java               # 1:1 User profile with trustScore & badge
│       │   │   │   ├── NgoProfile.java                 # 1:1 User profile with registrationNo & serviceArea
│       │   │   │   ├── Role.java                       # ADMIN, DONOR, NGO -> ROLE_* authority mapping
│       │   │   │   └── User.java                       # Core auth entity (users table)
│       │   │   ├── repository/
│       │   │   │   ├── BiogasDisposalRepository.java
│       │   │   │   ├── CollectionRequestRepository.java
│       │   │   │   ├── DonationRepository.java         # Includes PESSIMISTIC_WRITE lock & sorted feed queries
│       │   │   │   ├── DonorProfileRepository.java
│       │   │   │   ├── NgoProfileRepository.java
│       │   │   │   └── UserRepository.java
│       │   │   ├── security/
│       │   │   │   ├── CustomUserDetailsService.java   # Loads User & ROLE_* authority
│       │   │   │   ├── JwtAuthenticationFilter.java    # Stateless Bearer JWT filter
│       │   │   │   ├── JwtService.java                 # HS256 JWT generation & validation
│       │   │   │   └── SecurityConfig.java             # CORS, stateless session & URL RBAC rules
│       │   │   └── service/
│       │   │       ├── AdminManagementService.java     # FK-safe donor/NGO/donation listing & deletion
│       │   │       ├── AuthService.java                # Signup (blocks ADMIN), login & JWT issuing
│       │   │       ├── DonationService.java            # Claims, OTP verification, biogas & statistics
│       │   │       ├── ProfileService.java             # Donor & NGO profile upsert
│       │   │       ├── SchedulerService.java           # 30s scheduled claim timeout & donation expiry
│       │   │       └── TrustScoreService.java          # Trust score & badge recalculation
│       │   └── resources/
│       │       ├── application.properties              # Env-driven DB, JWT, CORS, Admin & scheduler config
│       │       └── db/
│       │           └── schema.sql                      # Reference SQL DDL for all 6 tables & indexes
│       └── test/
│           ├── java/com/smartfood/
│           │   ├── AdminAndTimeoutTests.java           # 10-min OTP timeout & admin CRUD tests
│           │   ├── BiogasFlowTests.java                # Expiry scheduler & biogas claim/dispose tests
│           │   ├── DonationFlowTests.java              # One-way partial claims, urgency & cancellation tests
│           │   ├── JpaSchemaTests.java                 # @DataJpaTest schema & entity relationship tests
│           │   ├── OtpAndTrustTests.java               # OTP/QR, pickup verification & trust score tests
│           │   └── SecurityRbacTests.java              # JWT auth & role-based endpoint access tests
│           └── resources/
│               └── application.properties              # Isolated H2 test configuration
│
└── frontend/
    ├── index.html                             # App HTML entry
    ├── package.json                           # React, Vite, Router, Axios, Lucide, qrcode.react
    ├── vite.config.js                         # Vite + React + Tailwind v4 plugin
    ├── vercel.json                            # Vercel SPA rewrite fallback -> /index.html
    ├── .env.example                           # Example VITE_API_BASE_URL config
    ├── .env                                   # Local Vite env (not for production secrets)
    ├── public/
    │   └── _redirects                         # Netlify / Cloudflare Pages SPA fallback -> /index.html
    └── src/
        ├── main.jsx                           # React root mount
        ├── App.jsx                            # BrowserRouter + role-protected routes
        ├── index.css                          # Tailwind CSS v4 import
        ├── api/
        │   └── axiosClient.js                 # Axios instance with JWT request & 401 response interceptors
        ├── components/
        │   ├── DashboardShell.jsx             # Starter shell component
        │   ├── Navbar.jsx                     # Role-filtered navigation bar & logout
        │   └── ProtectedRoute.jsx             # Route guard checking auth & allowedRoles
        ├── context/
        │   └── AuthContext.jsx                # Auth state, localStorage persistence & ROLE_HOME redirect
        ├── pages/
        │   ├── LoginPage.jsx                  # Login & Register (DONOR / NGO only)
        │   ├── DonorDashboard.jsx             # Post surplus food, active claims, OTP/QR modal + 10m timer
        │   ├── NgoDashboard.jsx               # Available feed (<3h URGENT countdown), claims, OTP modal & biogas tab
        │   └── AdminDashboard.jsx             # Impact cards + Donors/NGOs/Donations/Requests/Biogas management
        └── utils/
            └── formatters.js                  # Countdown timers, claim expiry check & status badge styles
```

---

## Database Schema (SQL)

1. **`users`** — `id`, `name`, `email` (unique), `password` (BCrypt), `role` (`ADMIN` | `DONOR` | `NGO`)
2. **`donor_profiles`** — `id`, `user_id` (1:1 FK), `organization_name`, `pickup_address`, `trust_score` (`5.0`), `completed_donations` (`0`), `cancelled_donations` (`0`), `badge` (`NEW_DONOR`)
3. **`ngo_profiles`** — `id`, `user_id` (1:1 FK), `organization_name`, `registration_no` (unique), `pickup_address`, `service_area`
4. **`donations`** — `id`, `donor_id` (FK), `food_type`, `total_quantity`, `remaining_quantity`, `unit`, `pickup_location`, `expiry_time`, `status`, `created_at`
5. **`collection_requests`** — `id`, `donation_id` (FK), `ngo_user_id` (FK), `requested_quantity`, `status`, `pickup_otp`, `otp_verified`, `created_at`, `claim_expires_at`, `verified_at`
6. **`biogas_disposals`** — `id`, `donation_id` (1:1 FK), `partner_user_id` (FK), `diverted_quantity`, `disposed`, `assigned_at`, `disposed_at`

---

## REST API & RBAC Summary

| Method | Endpoint | Allowed Roles | Description |
| --- | --- | --- | --- |
| `POST` | `/api/auth/register` | Public (`DONOR`, `NGO` only) | Register user (`ADMIN` blocked with `403`) |
| `POST` | `/api/auth/login` | Public | Authenticate and return JWT + user info |
| `POST` | `/api/donors` | `ROLE_DONOR`, `ROLE_ADMIN` | Create/update `DonorProfile` |
| `GET` | `/api/donors/{donorId}/trust` | `ROLE_DONOR`, `ROLE_NGO`, `ROLE_ADMIN` | Fetch donor trust score, counts & badge |
| `POST` | `/api/ngos` | `ROLE_NGO`, `ROLE_ADMIN` | Create/update `NgoProfile` |
| `POST` | `/api/donations` | `ROLE_DONOR` | List surplus food (`remainingQuantity = totalQuantity`) |
| `GET` | `/api/donations/my` | `ROLE_DONOR` | List authenticated donor's donations |
| `GET` | `/api/donations/available` | `ROLE_NGO`, `ROLE_ADMIN` | Non-expired claimable donations sorted by `expiryTime` ASC |
| `GET` | `/api/donations/{id}/requests` | `ROLE_DONOR`, `ROLE_ADMIN` | View claims with 4-digit `pickupOtp` & `qrPayload` |
| `GET` | `/api/donations/requests/my` | `ROLE_NGO` | List NGO's own claims (OTP masked) with `claimExpiresAt` |
| `POST` | `/api/donations/{id}/request` | `ROLE_NGO` | Partial/full claim (`+10m` OTP window, generates OTP & QR) |
| `POST` | `/api/donations/requests/{requestId}/verify-pickup` | `ROLE_NGO`, `ROLE_ADMIN` | Verify 4-digit OTP → `COLLECTED` & increment trust score |
| `PUT` | `/api/donations/{id}/status` | `ROLE_DONOR`, `ROLE_ADMIN` | Controlled status updates / pre-expiry claim cancellation |
| `GET` | `/api/donations/expired-biogas` | `ROLE_NGO`, `ROLE_ADMIN`, `ROLE_DONOR` | List `EXPIRED_FOR_BIOGAS` & `BIOGAS_ASSIGNED` items |
| `POST` | `/api/donations/{id}/biogas-claim` | `ROLE_NGO`, `ROLE_ADMIN` | Assign expired food to biogas (`BIOGAS_ASSIGNED`) |
| `PUT` | `/api/donations/{id}/biogas-dispose` | `ROLE_NGO`, `ROLE_ADMIN`, `ROLE_DONOR` | Mark disposed (`DISPOSED_TO_BIOGAS`) & update statistics |
| `GET` | `/api/donations/statistics` | Authenticated | Totals: donations, listed, claimed, collected, biogas diverted |
| `GET` | `/api/admin/overview` | `ROLE_ADMIN` | Full stats, donations, requests & biogas ledger |
| `GET` / `DELETE` | `/api/admin/donors`, `/api/admin/donors/{id}` | `ROLE_ADMIN` | List or remove donor accounts & dependents |
| `GET` / `DELETE` | `/api/admin/ngos`, `/api/admin/ngos/{id}` | `ROLE_ADMIN` | List or remove NGOs (restores active unclaimed quantities) |
| `GET` / `DELETE` | `/api/admin/donations`, `/api/admin/donations/{id}` | `ROLE_ADMIN` | List or remove donation records |

---

## Configuration & Running Locally

### Environment Variables

**Backend (`backend/src/main/resources/application.properties`)**
- `PORT` (default: `8080`)
- `DB_URL` (default: `jdbc:h2:mem:smartfood;MODE=MySQL;DB_CLOSE_DELAY=-1`)
- `DB_USERNAME` (default: `sa`) / `DB_PASSWORD` (default: empty)
- `DDL_AUTO` (default: `update`)
- `JWT_SECRET` / `JWT_EXPIRATION_MS` (default: `86400000`)
- `CORS_ALLOWED_ORIGINS` (default: `http://localhost:5173`)
- `ADMIN_EMAIL` (default: `admin@smartfood.com`) / `ADMIN_PASSWORD` (default: `Admin@12345`)
- `EXPIRY_SCHEDULER_RATE_MS` (default: `30000`)

**Frontend (`frontend/.env`)**
- `VITE_API_BASE_URL` (default: `http://localhost:8080/api`)

### Option 1: Local Dev (Maven + Vite)

```bash
# 1. Start Backend
cd backend
mvn spring-boot:run

# 2. Start Frontend (in another terminal)
cd frontend
npm install
npm run dev
```

### Option 2: Docker Compose (Spring Boot + PostgreSQL)

```bash
docker compose up --build -d
```

- Backend API runs on `http://localhost:8080`
- PostgreSQL 16 runs on `localhost:5432` (`smartfood` / `smartfood`)
- Run frontend locally against Docker backend with `VITE_API_BASE_URL=http://localhost:8080/api`

---

## Tests & Verification

```bash
# Backend integration & JPA test suite (6 test classes)
mvn -f backend/pom.xml test

# Frontend production bundle
npm --prefix frontend run build
```

See [VERIFICATION_CHECKLIST.md](./VERIFICATION_CHECKLIST.md) for the step-by-step manual smoke & RBAC test plan.
