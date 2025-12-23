"""
Test script to verify Smart Filtering triggers Gemini API for critical scenarios.
This sends a request with 'bad' data that should bypass the normal operations filter.
"""

import requests
import json

# AI Service endpoint
API_URL = "http://localhost:8000/predict"

# Create a test payload simulating a CRITICAL scenario
# This should trigger Gemini because:
# - predicted_delay_minutes = 45 (> 0)
# - weather_code = 95 (Thunderstorm, > 2)
test_payload = {
    "request_id": "TEST-CRITICAL-001",
    "vehicles": [
        {
            "icao24": "TEST-CRITICAL-01",
            "callsign": "CRITICAL01",
            "longitude": 8.5,
            "latitude": 50.0,
            "velocity": 150.0,
            "baro_altitude": 5000.0,
            "on_ground": False
        }
    ],
    "weather": {
        "latitude": 48.8,
        "longitude": 2.3,
        "temperature": 18.0,
        "wind_speed": 80.0,  # High wind
        "wind_direction": 270.0,
        "precipitation": 25.0,  # Heavy rain
        "cloud_cover": 100.0,
        "weather_code": 95,  # Thunderstorm!
        "weather_description": "Thunderstorm with heavy rain"
    },
    "region": "Europe",
    "data_quality_score": 0.9
}

print("=" * 60)
print("SMART FILTERING TEST - CRITICAL SCENARIO")
print("=" * 60)
print("\nTest Data:")
print(f"  • Vehicle ID: TEST-CRITICAL-01")
print(f"  • Weather Code: 95 (Thunderstorm)")
print(f"  • Wind Speed: 80 km/h")
print(f"  • Precipitation: 25 mm")
print(f"  • Expected: Gemini API SHOULD be called!")
print("\n" + "=" * 60)

try:
    print("\nSending request to:", API_URL)
    response = requests.post(
        API_URL,
        json=test_payload,
        headers={"Content-Type": "application/json"},
        timeout=120
    )
    
    print(f"\nStatus Code: {response.status_code}")
    
    if response.status_code == 200:
        result = response.json()
        
        print("\n" + "=" * 60)
        print("PREDICTION RESULT")
        print("=" * 60)
        print(f"\nRequest ID: {result.get('request_id')}")
        print(f"Prediction Valid: {result.get('prediction_valid')}")
        print(f"Confidence Score: {result.get('confidence_score')}")
        print(f"Processing Time: {result.get('processing_time_ms')} ms")
        
        delay = result.get('delay_prediction', {})
        print(f"\nDelay Prediction:")
        print(f"  • Predicted Delay: {delay.get('predicted_delay_minutes')} min")
        print(f"  • Delay Probability: {delay.get('delay_probability')}")
        print(f"  • Severity: {delay.get('severity')}")
        print(f"  • Primary Cause: {delay.get('primary_cause')}")
        
        print("\n" + "=" * 60)
        print("RECOMMENDATIONS")
        print("=" * 60)
        recommendations = result.get('recommendations', [])
        for i, rec in enumerate(recommendations, 1):
            print(f"  {i}. {rec}")
        
        print("\n" + "=" * 60)
        print("GEMINI AI ANALYSIS")
        print("=" * 60)
        gemini_analysis = result.get('gemini_analysis', 'N/A')
        print(f"\n{gemini_analysis}")
        
        # Verify if Gemini was called
        print("\n" + "=" * 60)
        if "Normal operations" in str(recommendations) and "No AI analysis required" in str(gemini_analysis):
            print("❌ FAILED: Smart filter returned 'Normal operations' - Gemini was NOT called!")
        elif "Error generating AI analysis" in str(gemini_analysis):
            print("⚠️  Gemini API was called but returned an error (likely rate limit)")
            print("    This confirms the smart filtering bypass worked!")
        else:
            print("✅ SUCCESS: Gemini AI analysis was generated!")
        print("=" * 60)
        
    else:
        print(f"\nError Response: {response.text}")
        
except requests.exceptions.ConnectionError:
    print("\n❌ ERROR: Could not connect to the AI service.")
    print("   Make sure the FastAPI server is running on http://localhost:8000")
except Exception as e:
    print(f"\n❌ ERROR: {e}")
