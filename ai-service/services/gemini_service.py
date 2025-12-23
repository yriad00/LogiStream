"""
Gemini AI Service
Generates corrective action recommendations using Google Gemini API
"""

import logging
from typing import List, Optional
from google import genai
from google.genai import types

from config import get_settings
from models.schemas import VehicleData, WeatherData, DelayPrediction

logger = logging.getLogger(__name__)


class GeminiService:
    """
    Service for generating AI-powered recommendations using Google Gemini.
    Provides contextual analysis and corrective actions based on prediction data.
    """
    
    def __init__(self):
        self.settings = get_settings()
        self.client = None
        self._configure()
    
    def _configure(self):
        """Configure the Gemini API client"""
        if self.settings.gemini_api_key:
            try:
                self.client = genai.Client(api_key=self.settings.gemini_api_key)
                logger.info("Gemini API configured successfully")
            except Exception as e:
                logger.error(f"Failed to configure Gemini API: {e}")
                self.client = None
        else:
            logger.warning("Gemini API key not configured. Using fallback recommendations.")
    
    def is_configured(self) -> bool:
        """Check if Gemini is properly configured"""
        return self.client is not None
    
    async def generate_recommendations(
        self,
        prediction: DelayPrediction,
        weather: WeatherData,
        vehicle_count: int,
        region: Optional[str] = None
    ) -> tuple[List[str], str]:
        """
        Generate AI-powered recommendations based on the prediction data.
        
        Returns:
            Tuple of (list of recommendations, detailed analysis)
        """
        # Smart filtering: Only call Gemini API if action is needed
        # Skip API call if: no delay predicted AND weather is clear (code 0-2)
        needs_ai_analysis = self._needs_ai_analysis(prediction, weather)
        
        if not needs_ai_analysis:
            logger.info("Normal conditions detected - skipping Gemini API call to save quota")
            return (
                ["Normal operations - No intervention needed"],
                "Conditions are normal. No AI analysis required."
            )
        
        if not self.is_configured():
            return self._get_fallback_recommendations(prediction, weather), \
                   "Gemini API not configured - using rule-based recommendations"
        
        try:
            prompt = self._build_prompt(prediction, weather, vehicle_count, region)
            
            # Use new google.genai Client API
            response = self.client.models.generate_content(
                model=self.settings.gemini_model,
                contents=prompt,
                config=types.GenerateContentConfig(
                    max_output_tokens=self.settings.max_tokens,
                    temperature=0.7
                )
            )
            
            # Parse the response
            analysis = response.text
            recommendations = self._extract_recommendations(analysis)
            
            logger.info(f"Generated {len(recommendations)} recommendations from Gemini")
            return recommendations, analysis
            
        except Exception as e:
            logger.error(f"Gemini API error: {e}")
            return self._get_fallback_recommendations(prediction, weather), \
                   f"Error generating AI analysis: {str(e)}"
    
    def _needs_ai_analysis(self, prediction: DelayPrediction, weather: WeatherData) -> bool:
        """
        Determine if AI analysis is needed based on conditions.
        
        Returns True if:
        - Predicted delay > 0 minutes, OR
        - Weather code indicates bad weather (> 2 = not clear sky)
        """
        # Check if there's a predicted delay
        if prediction.predicted_delay_minutes > 0:
            logger.info(f"AI analysis needed: delay predicted ({prediction.predicted_delay_minutes} min)")
            return True
        
        # Check if weather is not clear (weather_code > 2 means not clear sky)
        # 0 = Clear sky, 1 = Mainly clear, 2 = Partly cloudy
        # 3+ = Overcast, fog, rain, snow, etc.
        if weather.weather_code is not None and weather.weather_code > 2:
            logger.info(f"AI analysis needed: bad weather (code {weather.weather_code})")
            return True
        
        return False
    
    def _build_prompt(
        self,
        prediction: DelayPrediction,
        weather: WeatherData,
        vehicle_count: int,
        region: Optional[str]
    ) -> str:
        """Build the prompt for Gemini"""
        
        weather_info = f"""
        - Temperature: {weather.temperature}°C
        - Wind Speed: {weather.wind_speed} km/h
        - Wind Direction: {weather.wind_direction}°
        - Precipitation: {weather.precipitation} mm
        - Cloud Cover: {weather.cloud_cover}%
        - Weather Condition: {weather.weather_description}
        """
        
        prediction_info = f"""
        - Predicted Delay: {prediction.predicted_delay_minutes} minutes
        - Delay Probability: {prediction.delay_probability:.1%}
        - Severity: {prediction.severity}
        - Primary Cause: {prediction.primary_cause}
        - Affected Vehicles: {len(prediction.affected_vehicles)}
        """
        
        prompt = f"""You are a logistics operations expert AI assistant for the LogiStream predictive logistics system.

Analyze the following real-time logistics situation and provide actionable recommendations.

**Region:** {region or 'Europe'}
**Total Active Vehicles:** {vehicle_count}

**Current Weather Conditions:**
{weather_info}

**Delay Prediction Analysis:**
{prediction_info}

**Task:**
1. Analyze the situation considering weather impact on logistics operations
2. Consider the severity level and affected vehicles
3. Provide 3-5 specific, actionable recommendations for logistics operators
4. Consider alternative routes, scheduling adjustments, and communication needs

**Response Format:**
First, provide a brief analysis paragraph (2-3 sentences).
Then, list your recommendations as bullet points starting with "•".

Be concise and practical. Focus on immediate actions that can mitigate delays."""

        return prompt
    
    def _extract_recommendations(self, analysis: str) -> List[str]:
        """Extract bullet point recommendations from the analysis"""
        recommendations = []
        
        lines = analysis.split('\n')
        for line in lines:
            line = line.strip()
            # Look for bullet points or numbered items
            if line.startswith('•') or line.startswith('-') or line.startswith('*'):
                rec = line.lstrip('•-* ').strip()
                if rec and len(rec) > 10:  # Filter out very short items
                    recommendations.append(rec)
            elif len(line) > 2 and line[0].isdigit() and line[1] in '.):':
                rec = line[2:].lstrip(' .):').strip()
                if rec and len(rec) > 10:
                    recommendations.append(rec)
        
        # If no bullet points found, try to extract sentences
        if not recommendations and analysis:
            sentences = analysis.split('.')
            recommendations = [
                s.strip() + '.' for s in sentences 
                if len(s.strip()) > 20 and 'recommend' in s.lower()
            ][:5]
        
        return recommendations[:5]  # Limit to 5 recommendations
    
    def _get_fallback_recommendations(
        self, 
        prediction: DelayPrediction, 
        weather: WeatherData
    ) -> List[str]:
        """Generate rule-based recommendations when Gemini is unavailable"""
        recommendations = []
        
        # Severity-based recommendations
        if prediction.severity == "CRITICAL":
            recommendations.append(
                "URGENT: Consider suspending non-essential logistics operations until conditions improve"
            )
            recommendations.append(
                "Activate emergency protocols and notify all affected stakeholders immediately"
            )
        elif prediction.severity == "HIGH":
            recommendations.append(
                "Delay non-priority shipments and prioritize time-sensitive deliveries"
            )
            recommendations.append(
                "Prepare alternative routing options for affected corridors"
            )
        elif prediction.severity == "MEDIUM":
            recommendations.append(
                "Monitor conditions closely and prepare contingency plans"
            )
        
        # Weather-specific recommendations
        if weather.weather_code is not None:
            if weather.weather_code >= 95:
                recommendations.append(
                    "Avoid operations in thunderstorm-affected areas; seek safe holding positions"
                )
            elif weather.weather_code >= 71:
                recommendations.append(
                    "Reduce speeds and increase following distances due to snow/ice conditions"
                )
            elif weather.weather_code >= 45:
                recommendations.append(
                    "Enable enhanced visibility equipment and reduce operational speeds"
                )
        
        # Wind recommendations
        if weather.wind_speed and weather.wind_speed > 60:
            recommendations.append(
                f"High wind advisory ({weather.wind_speed} km/h): Secure loose cargo and consider wind direction for route planning"
            )
        
        # Delay-specific recommendations
        if prediction.predicted_delay_minutes > 30:
            recommendations.append(
                f"Expected {prediction.predicted_delay_minutes} minute delays: Notify customers and adjust ETAs accordingly"
            )
        
        # Ensure at least one recommendation
        if not recommendations:
            recommendations.append(
                "Continue normal operations with standard monitoring"
            )
        
        return recommendations[:5]
