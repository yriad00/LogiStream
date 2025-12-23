"""
Pydantic schemas for strict JSON validation
All data exchanged between services is validated against these schemas
"""

from pydantic import BaseModel, Field, field_validator
from typing import Optional, List
from datetime import datetime


class VehicleData(BaseModel):
    """Vehicle/aircraft data from OpenSky API"""
    
    icao24: Optional[str] = Field(None, description="Unique ICAO 24-bit address")
    callsign: Optional[str] = Field(None, description="Callsign of the vehicle")
    origin_country: Optional[str] = Field(None, description="Country of origin")
    time_position: Optional[int] = Field(None, description="Unix timestamp of position report")
    last_contact: Optional[int] = Field(None, description="Unix timestamp of last contact")
    longitude: float = Field(..., ge=-180, le=180, description="Longitude in degrees")
    latitude: float = Field(..., ge=-90, le=90, description="Latitude in degrees")
    baro_altitude: Optional[float] = Field(None, description="Barometric altitude in meters")
    on_ground: Optional[bool] = Field(None, description="Whether aircraft is on ground")
    velocity: Optional[float] = Field(None, ge=0, description="Ground speed in m/s")
    true_track: Optional[float] = Field(None, ge=0, le=360, description="True track in degrees")
    vertical_rate: Optional[float] = Field(None, description="Vertical rate in m/s")
    geo_altitude: Optional[float] = Field(None, description="Geometric altitude in meters")
    squawk: Optional[str] = Field(None, description="Transponder code")
    spi: Optional[bool] = Field(None, description="Special purpose indicator")
    position_source: Optional[int] = Field(None, description="Position source")
    timestamp: Optional[datetime] = Field(None, description="Data timestamp")

    class Config:
        json_schema_extra = {
            "example": {
                "icao24": "abc123",
                "callsign": "DLH1234",
                "origin_country": "Germany",
                "longitude": 8.5,
                "latitude": 50.0,
                "velocity": 250.0,
                "baro_altitude": 10000.0,
                "on_ground": False
            }
        }


class WeatherData(BaseModel):
    """Weather data from Open-Meteo API"""
    
    latitude: float = Field(..., ge=-90, le=90, description="Latitude")
    longitude: float = Field(..., ge=-180, le=180, description="Longitude")
    temperature: Optional[float] = Field(None, description="Temperature in Celsius")
    humidity: Optional[int] = Field(None, ge=0, le=100, description="Relative humidity %")
    wind_speed: Optional[float] = Field(None, ge=0, description="Wind speed in km/h")
    wind_direction: Optional[float] = Field(None, ge=0, le=360, description="Wind direction in degrees")
    precipitation: Optional[float] = Field(None, ge=0, description="Precipitation in mm")
    weather_code: Optional[int] = Field(None, description="WMO weather code")
    visibility: Optional[float] = Field(None, ge=0, description="Visibility in meters")
    cloud_cover: Optional[int] = Field(None, ge=0, le=100, description="Cloud cover %")
    pressure: Optional[float] = Field(None, description="Surface pressure in hPa")
    weather_description: Optional[str] = Field(None, description="Human-readable weather")
    timestamp: Optional[datetime] = Field(None, description="Data timestamp")

    class Config:
        json_schema_extra = {
            "example": {
                "latitude": 48.8566,
                "longitude": 2.3522,
                "temperature": 15.5,
                "humidity": 65,
                "wind_speed": 20.0,
                "weather_code": 3,
                "weather_description": "Overcast"
            }
        }


class EnrichedDataRequest(BaseModel):
    """Combined request payload from Spring service"""
    
    request_id: str = Field(..., description="Unique request identifier")
    vehicles: List[VehicleData] = Field(..., description="List of vehicle data")
    weather: WeatherData = Field(..., description="Weather data for the region")
    enrichment_timestamp: Optional[datetime] = Field(None, description="When data was enriched")
    data_quality_score: Optional[float] = Field(None, ge=0, le=1, description="Data quality score")
    region: Optional[str] = Field(None, description="Region name")

    @field_validator('vehicles')
    @classmethod
    def validate_vehicles(cls, v):
        if not v:
            # Allow empty list but log warning - will use fallback predictions
            return []
        return v

    class Config:
        json_schema_extra = {
            "example": {
                "request_id": "550e8400-e29b-41d4-a716-446655440000",
                "vehicles": [{
                    "icao24": "abc123",
                    "callsign": "DLH1234",
                    "longitude": 8.5,
                    "latitude": 50.0,
                    "velocity": 250.0
                }],
                "weather": {
                    "latitude": 48.8566,
                    "longitude": 2.3522,
                    "temperature": 15.5,
                    "wind_speed": 20.0
                },
                "region": "Europe"
            }
        }


class DelayPrediction(BaseModel):
    """Delay prediction details"""
    
    predicted_delay_minutes: int = Field(0, ge=0, description="Predicted delay in minutes")
    delay_probability: float = Field(0.0, ge=0, le=1, description="Probability of delay")
    severity: str = Field("NONE", description="Severity level: NONE, LOW, MEDIUM, HIGH, CRITICAL")
    affected_vehicles: List[str] = Field(default_factory=list, description="Affected vehicle callsigns")
    primary_cause: Optional[str] = Field(None, description="Primary cause of delay")


class PredictionResponse(BaseModel):
    """AI prediction response sent back to Spring service"""
    
    request_id: str = Field(..., description="Original request identifier")
    prediction_valid: bool = Field(..., description="Whether prediction meets confidence threshold")
    confidence_score: float = Field(..., ge=0, le=1, description="Confidence score of prediction")
    delay_prediction: DelayPrediction = Field(..., description="Delay prediction details")
    recommendations: List[str] = Field(default_factory=list, description="AI recommendations")
    gemini_analysis: Optional[str] = Field(None, description="Detailed Gemini analysis")
    processing_time_ms: int = Field(0, ge=0, description="Processing time in milliseconds")
    timestamp: datetime = Field(default_factory=datetime.utcnow, description="Response timestamp")
    error_message: Optional[str] = Field(None, description="Error message if any")

    class Config:
        json_schema_extra = {
            "example": {
                "request_id": "550e8400-e29b-41d4-a716-446655440000",
                "prediction_valid": True,
                "confidence_score": 0.92,
                "delay_prediction": {
                    "predicted_delay_minutes": 15,
                    "delay_probability": 0.75,
                    "severity": "MEDIUM",
                    "affected_vehicles": ["DLH1234", "AFR5678"],
                    "primary_cause": "Adverse weather conditions"
                },
                "recommendations": [
                    "Consider rerouting through alternative corridors",
                    "Notify affected carriers of potential delays"
                ],
                "gemini_analysis": "Based on current weather patterns...",
                "processing_time_ms": 245
            }
        }


class HealthResponse(BaseModel):
    """Health check response"""
    
    status: str = Field("UP", description="Service status")
    service: str = Field("LogiStream AI Service", description="Service name")
    gemini_configured: bool = Field(False, description="Whether Gemini API key is set")
