# Last Mile Navigator

A Spring Boot + React WhatsApp-based patient monitoring system with Google Fit / Fossil watch integration for post-discharge care coordination.

**Features:**
- Real-time patient check-ins via WhatsApp
- Wearable activity tracking (Google Fit integration — steps, heart rate, distance, calories)
- AI-powered patient communication (Gemini + Groq LLM)
- Return-to-work scoring based on activity trends
- Silence detection & caregiver alerts
- Responsive dashboard for healthcare providers

---

## Prerequisites

### Backend (Spring Boot 3.3.5)
- **Java**: JDK 17+
- **Maven**: 3.8+
- **PostgreSQL**: 12+

### Frontend (React + Vite)
- **Node.js**: 18+ (with npm)

---

## Setup Instructions

### 1. Backend Setup

#### 1.1 Database (PostgreSQL)

Create a local PostgreSQL database:

```bash
createdb lastmile_db
```

Or if using psql:

```sql
CREATE DATABASE lastmile_db;
```

Default credentials (can override via env vars):
- User: `postgres`
- Password: `postgres`
- Host: `localhost:5432`

#### 1.2 Required API Keys

Create a file named `application-local.properties` in `src/main/resources/`:

```bash
cp src/main/resources/application.properties src/main/resources/application-local.properties
```

Edit `application-local.properties` and add your keys:

**Google OAuth (Google Fit):**
- Get from [Google Cloud Console](https://console.cloud.google.com/)
- Create OAuth 2.0 Client ID, enable Google Fit API
- Add scopes in OAuth Consent Screen:
  - `https://www.googleapis.com/auth/fitness.activity.read`
  - `https://www.googleapis.com/auth/fitness.heart_rate.read`
  - `https://www.googleapis.com/auth/fitness.location.read`
  - `https://www.googleapis.com/auth/fitness.sleep.read`

```properties
google.client.id=YOUR_GOOGLE_CLIENT_ID
google.client.secret=YOUR_GOOGLE_CLIENT_SECRET
google.redirect.uri=http://localhost:8080
```

**Gemini API (Primary AI):**
- Get from [Google AI Studio](https://makersuite.google.com/app/apikey)

```properties
gemini.api.key=YOUR_GEMINI_API_KEY
gemini.model=gemini-2.5-flash
```

**Groq API (Fallback AI):**
- Get from [Groq Console](https://console.groq.com/keys)

```properties
groq.api.key=YOUR_GROQ_API_KEY
groq.model=openai/gpt-oss-120b
```

**Twilio (WhatsApp):**
- Get from [Twilio Console](https://console.twilio.com/)

```properties
twilio.account.sid=YOUR_TWILIO_ACCOUNT_SID
twilio.auth.token=YOUR_TWILIO_AUTH_TOKEN
twilio.whatsapp.from=whatsapp:+14155238886
```

#### 1.3 Build & Run Backend

```bash
cd lastmile-navigator

export SPRING_PROFILES_ACTIVE=local

mvn clean compile

mvn spring-boot:run
```

Backend runs on `http://localhost:8080`

### 2. Frontend Setup

```bash
cd dashboard

npm install

npm run dev
```

Dashboard runs on `http://localhost:5173`

---

## Running Both Services

**Terminal 1 (Backend):**
```bash
cd lastmile-navigator
export SPRING_PROFILES_ACTIVE=local
mvn spring-boot:run
```

**Terminal 2 (Frontend):**
```bash
cd lastmile-navigator/dashboard
npm run dev
```

---

## Project Structure

```
lastmile-navigator/
├── src/main/java/com/lastmile/
│   ├── controller/          # REST endpoints
│   ├── service/             # Business logic
│   ├── domain/              # JPA entities
│   └── repository/          # Database access
├── src/main/resources/
│   ├── application.properties         # Main config
│   └── application-local.properties   # LOCAL ONLY (in .gitignore)
├── dashboard/               # React + Vite frontend
│   ├── src/
│   ├── package.json
│   └── vite.config.js
├── pom.xml                  # Maven
└── README.md
```

---

## Key Points

- **Secrets Management**: `application-local.properties` is in `.gitignore` — never commit credentials
- **PostgreSQL**: Auto-creates tables via Hibernate DDL
- **Google Fit**: Requires OAuth + scopes added to Google Cloud Console
- **WhatsApp**: Optional, requires Twilio account
- **AI Models**: Gemini is primary, Groq is fallback

---

## Contributing

1. Create a feature branch from main
2. Make your changes
3. Do NOT commit `application-local.properties`
4. Push to your fork and open a PR

---

## Support

For issues, open a GitHub issue or contact the team.
