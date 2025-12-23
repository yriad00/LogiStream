# LogiStream - Real-Time Predictive Logistics System

A microservices-based real-time logistics prediction system using Spring WebFlux and Python FastAPI with Gemini AI integration.

## Architecture

```
┌─────────────────┐     ┌──────────────────┐     ┌─────────────┐
│  OpenSky API    │────▶│  Spring WebFlux  │────▶│  Python AI  │
│  Open-Meteo API │     │   Backend :8080  │     │ Service:8000│
└─────────────────┘     └────────┬─────────┘     └──────┬──────┘
                                 │                      │
                                 ▼                      ▼
                        ┌────────────────┐      ┌──────────────┐
                        │  Redis :6379   │      │  Gemini API  │
                        │  (Quota Cache) │      │ (AI Analysis)│
                        └────────────────┘      └──────────────┘
```

---

## Step-by-Step Execution Guide

### Prerequisites

- **Java 17+** (for Spring Boot)
- **Maven 3.8+** (for building)
- **Python 3.10+** (for AI service)
- **Docker** (for Redis)
- **Google Gemini API Key** (from https://aistudio.google.com/)

---

## Step 1: Start Redis (Required for Caching)

Redis is required for API quota management.

```bash
# Navigate to project root
cd logistream

# Start Redis using Docker
docker-compose up -d redis

# Verify Redis is running
docker ps | grep redis
```

Expected output:
```
logistream-redis   redis:7-alpine   "..."   Up   0.0.0.0:6379->6379/tcp
```

---

## Step 2: Start the AI Microservice (Python)

### 2.1 Navigate to AI Service Directory

```bash
cd logistream/ai-service
```

### 2.2 Create Virtual Environment

```bash
# Windows
python -m venv venv
venv\Scripts\activate

# Linux/Mac
python3 -m venv venv
source venv/bin/activate
```

### 2.3 Install Dependencies

```bash
pip install -r requirements.txt
pip install google-genai
```

### 2.4 Configure API Key

**Option A: Edit config.py directly (for testing)**
```python
# In ai-service/config.py, line 14
gemini_api_key: str = "YOUR_GEMINI_API_KEY"
```

**Option B: Use environment variable**
```bash
# Windows PowerShell
$env:GEMINI_API_KEY = "YOUR_GEMINI_API_KEY"

# Linux/Mac
export GEMINI_API_KEY=YOUR_GEMINI_API_KEY
```

### 2.5 Start the AI Service

```bash
# Development mode with auto-reload
uvicorn main:app --reload --port 8000

# Production mode
uvicorn main:app --host 0.0.0.0 --port 8000
```

### 2.6 Verify AI Service is Running

```bash
curl http://localhost:8000/health
```

Expected output:
```json
{"status":"UP","service":"LogiStream AI Service","gemini_configured":true}
```

---

## Step 3: Start the Core Backend (Spring WebFlux)

### 3.1 Navigate to Backend Directory

```bash
cd logistream/backend
```

### 3.2 Build the Project

```bash
# Windows (if Maven is not in PATH, use IntelliJ's bundled Maven)
mvn clean install -DskipTests

# Or with full path (if Maven not in PATH)
& "C:\Program Files\JetBrains\IntelliJ IDEA Community Edition 2024.1.4\plugins\maven\lib\maven3\bin\mvn.cmd" clean package -DskipTests
```

### 3.3 Run the Spring Boot Application

**Option A: Using Maven**
```bash
mvn spring-boot:run
```

**Option B: Using JAR file**
```bash
java -jar target/logistream-backend-0.0.1-SNAPSHOT.jar
```

### 3.4 Verify Backend is Running

```bash
curl http://localhost:8080/api/logistream/health
```

Expected output:
```json
{"service":"LogiStream Backend","status":"UP"}
```

---

## Testing the System

### Test Normal Scenario (No Gemini Call)

```bash
curl -X POST http://localhost:8080/api/logistream/trigger
```

### Test Critical Scenario (Triggers Gemini)

```bash
cd ai-service
python test_anomaly.py
```

### Check API Quota Status

```bash
curl http://localhost:8080/api/logistream/quota
```

---

## API Endpoints

### Spring Backend (Port 8080)

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/logistream/trigger` | POST | Trigger prediction pipeline |
| `/api/logistream/quota` | GET | Check API quota status |
| `/api/logistream/health` | GET | Health check |
| `/actuator/health` | GET | Spring Actuator health |

### AI Service (Port 8000)

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/predict` | POST | Generate prediction |
| `/health` | GET | Health check |
| `/docs` | GET | Swagger UI documentation |

---

## Smart Filtering (Cost Optimization)

The AI service uses smart filtering to reduce API calls:

- **Normal conditions** (delay=0, weather_code ≤ 2): Returns static response, **no Gemini call**
- **Critical conditions** (delay > 0 OR weather_code > 2): **Calls Gemini for AI analysis**

---

## Troubleshooting

### Redis Connection Error
```bash
docker-compose up -d redis
```

### AI Service Port Already in Use
```bash
# Find and kill process using port 8000
netstat -ano | findstr :8000
taskkill /PID <PID> /F
```

### Gemini Rate Limit (429 Error)
Wait for quota reset or use a different API key.

---

## Quick Start Summary

```bash
# Terminal 1: Redis
docker-compose up -d redis

# Terminal 2: AI Service
cd ai-service
pip install -r requirements.txt
uvicorn main:app --port 8000

# Terminal 3: Spring Backend
cd backend
mvn spring-boot:run

# Terminal 4: Test
curl -X POST http://localhost:8080/api/logistream/trigger
```
