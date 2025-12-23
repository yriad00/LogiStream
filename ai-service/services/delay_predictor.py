"""
Delay Prediction Service
Analyzes vehicle positions and weather data to predict logistics delays
"""

import logging
import numpy as np
from typing import List, Tuple
from models.schemas import VehicleData, WeatherData, DelayPrediction

logger = logging.getLogger(__name__)


class DelayPredictor:
    """
    Delay prediction engine using weather and vehicle data analysis.
    Uses a rule-based approach with confidence scoring.
    Can be extended with ML models in production.
    """
    
    # Weather impact factors
    WEATHER_RISK_CODES = {
        0: 0.0,    # Clear sky
        1: 0.05,   # Mainly clear
        2: 0.1,    # Partly cloudy
        3: 0.15,   # Overcast
        45: 0.4,   # Fog
        48: 0.45,  # Depositing rime fog
        51: 0.2,   # Light drizzle
        53: 0.25,  # Moderate drizzle
        55: 0.3,   # Dense drizzle
        61: 0.3,   # Slight rain
        63: 0.4,   # Moderate rain
        65: 0.5,   # Heavy rain
        71: 0.35,  # Slight snow
        73: 0.5,   # Moderate snow
        75: 0.7,   # Heavy snow
        77: 0.45,  # Snow grains
        80: 0.35,  # Slight rain showers
        81: 0.45,  # Moderate rain showers
        82: 0.6,   # Violent rain showers
        85: 0.5,   # Slight snow showers
        86: 0.7,   # Heavy snow showers
        95: 0.8,   # Thunderstorm
        96: 0.85,  # Thunderstorm with slight hail
        99: 0.95,  # Thunderstorm with heavy hail
    }

    def __init__(self, confidence_threshold: float = 0.85):
        self.confidence_threshold = confidence_threshold

    def predict(
        self, 
        vehicles: List[VehicleData], 
        weather: WeatherData
    ) -> Tuple[DelayPrediction, float]:
        """
        Predict delays based on vehicle and weather data.
        
        Returns:
            Tuple of (DelayPrediction, confidence_score)
        """
        logger.info(f"Analyzing {len(vehicles)} vehicles with weather code {weather.weather_code}")
        
        # Calculate weather risk
        weather_risk = self._calculate_weather_risk(weather)
        
        # Analyze vehicle patterns
        vehicle_risk, affected_callsigns = self._analyze_vehicles(vehicles)
        
        # Combined risk assessment
        combined_risk = self._combine_risks(weather_risk, vehicle_risk)
        
        # Calculate delay prediction
        delay_minutes = self._estimate_delay_minutes(combined_risk)
        severity = self._determine_severity(combined_risk)
        primary_cause = self._determine_primary_cause(weather_risk, vehicle_risk, weather)
        
        # Calculate confidence score based on data quality
        confidence = self._calculate_confidence(vehicles, weather)
        
        prediction = DelayPrediction(
            predicted_delay_minutes=delay_minutes,
            delay_probability=min(combined_risk, 1.0),
            severity=severity,
            affected_vehicles=affected_callsigns[:10],  # Limit to top 10
            primary_cause=primary_cause
        )
        
        logger.info(
            f"Prediction: {delay_minutes} min delay, "
            f"severity={severity}, confidence={confidence:.2f}"
        )
        
        return prediction, confidence

    def _calculate_weather_risk(self, weather: WeatherData) -> float:
        """Calculate risk factor from weather conditions"""
        risk = 0.0
        
        # Weather code risk
        if weather.weather_code is not None:
            risk += self.WEATHER_RISK_CODES.get(weather.weather_code, 0.1)
        
        # Wind risk (high winds above 50 km/h increase risk)
        if weather.wind_speed is not None and weather.wind_speed > 50:
            wind_factor = min((weather.wind_speed - 50) / 50, 0.3)
            risk += wind_factor
        
        # Visibility risk (poor visibility below 5000m)
        if weather.visibility is not None and weather.visibility < 5000:
            visibility_factor = (5000 - weather.visibility) / 5000 * 0.3
            risk += visibility_factor
        
        # Heavy precipitation
        if weather.precipitation is not None and weather.precipitation > 5:
            precip_factor = min(weather.precipitation / 20, 0.2)
            risk += precip_factor
        
        # Temperature extremes (below -10 or above 40)
        if weather.temperature is not None:
            if weather.temperature < -10:
                risk += 0.2
            elif weather.temperature > 40:
                risk += 0.15
        
        return min(risk, 1.0)

    def _analyze_vehicles(self, vehicles: List[VehicleData]) -> Tuple[float, List[str]]:
        """Analyze vehicle patterns to identify at-risk vehicles"""
        if not vehicles:
            return 0.0, []
        
        at_risk_vehicles = []
        risk_factors = []
        
        for vehicle in vehicles:
            vehicle_risk = 0.0
            
            # Low velocity vehicles (potentially delayed)
            if vehicle.velocity is not None:
                if vehicle.velocity < 50 and not vehicle.on_ground:
                    vehicle_risk += 0.3
                    at_risk_vehicles.append(vehicle.callsign or vehicle.icao24)
            
            # High altitude descent rate (potential emergency)
            if vehicle.vertical_rate is not None and vehicle.vertical_rate < -15:
                vehicle_risk += 0.2
            
            # Very low altitude (potential holding pattern)
            if vehicle.baro_altitude is not None:
                if 1000 < vehicle.baro_altitude < 3000 and not vehicle.on_ground:
                    vehicle_risk += 0.1
            
            risk_factors.append(vehicle_risk)
        
        # Average risk across all vehicles
        avg_risk = np.mean(risk_factors) if risk_factors else 0.0
        
        # Higher risk if many vehicles affected
        if len(at_risk_vehicles) > len(vehicles) * 0.3:
            avg_risk += 0.15
        
        return min(float(avg_risk), 1.0), at_risk_vehicles

    def _combine_risks(self, weather_risk: float, vehicle_risk: float) -> float:
        """Combine weather and vehicle risks with weighting"""
        # Weather has higher impact on delays
        combined = (weather_risk * 0.6) + (vehicle_risk * 0.4)
        return min(combined, 1.0)

    def _estimate_delay_minutes(self, combined_risk: float) -> int:
        """Estimate delay in minutes based on combined risk"""
        if combined_risk < 0.1:
            return 0
        elif combined_risk < 0.25:
            return int(5 + combined_risk * 20)
        elif combined_risk < 0.5:
            return int(10 + combined_risk * 40)
        elif combined_risk < 0.75:
            return int(20 + combined_risk * 60)
        else:
            return int(45 + combined_risk * 75)

    def _determine_severity(self, combined_risk: float) -> str:
        """Determine severity level based on combined risk"""
        if combined_risk < 0.1:
            return "NONE"
        elif combined_risk < 0.25:
            return "LOW"
        elif combined_risk < 0.5:
            return "MEDIUM"
        elif combined_risk < 0.75:
            return "HIGH"
        else:
            return "CRITICAL"

    def _determine_primary_cause(
        self, 
        weather_risk: float, 
        vehicle_risk: float, 
        weather: WeatherData
    ) -> str:
        """Determine the primary cause of predicted delays"""
        if weather_risk > vehicle_risk:
            # Weather-related cause
            if weather.weather_code is not None:
                if weather.weather_code >= 95:
                    return "Severe thunderstorm activity"
                elif weather.weather_code >= 71:
                    return "Snow or ice conditions"
                elif weather.weather_code >= 61:
                    return "Heavy precipitation"
                elif weather.weather_code >= 45:
                    return "Low visibility due to fog"
                else:
                    return "Adverse weather conditions"
            return "Weather-related factors"
        else:
            # Traffic-related cause
            if vehicle_risk > 0.3:
                return "High traffic congestion"
            elif vehicle_risk > 0.15:
                return "Moderate traffic patterns"
            else:
                return "Normal traffic conditions"

    def _calculate_confidence(
        self, 
        vehicles: List[VehicleData], 
        weather: WeatherData
    ) -> float:
        """Calculate confidence score based on data quality and quantity"""
        confidence = 0.5  # Base confidence
        
        # More vehicles = higher confidence
        vehicle_count = len(vehicles)
        if vehicle_count >= 20:
            confidence += 0.2
        elif vehicle_count >= 10:
            confidence += 0.15
        elif vehicle_count >= 5:
            confidence += 0.1
        else:
            confidence += 0.05
        
        # Vehicle data completeness
        complete_vehicles = sum(
            1 for v in vehicles 
            if v.velocity is not None and v.baro_altitude is not None
        )
        if vehicles:
            completeness = complete_vehicles / len(vehicles)
            confidence += completeness * 0.15
        
        # Weather data completeness
        weather_fields = sum([
            weather.temperature is not None,
            weather.wind_speed is not None,
            weather.precipitation is not None,
            weather.visibility is not None,
            weather.weather_code is not None
        ])
        confidence += (weather_fields / 5) * 0.15
        
        return min(confidence, 1.0)
