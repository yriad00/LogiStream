"""
LogiStream AI Service - FastAPI Application
Main entry point for the AI prediction microservice
"""

import logging
import time
from contextlib import asynccontextmanager
from datetime import datetime
from typing import Optional

from fastapi import FastAPI, HTTPException, status
from fastapi.middleware.cors import CORSMiddleware
from pydantic import ValidationError

from config import get_settings
from models.schemas import (
    EnrichedDataRequest,
    PredictionResponse,
    DelayPrediction,
    HealthResponse
)
from services.delay_predictor import DelayPredictor
from services.gemini_service import GeminiService

# Configure logging
logging.basicConfig(
    level=logging.INFO,
    format='%(asctime)s - %(name)s - %(levelname)s - %(message)s'
)
logger = logging.getLogger(__name__)

# Global service instances
delay_predictor: Optional[DelayPredictor] = None
gemini_service: Optional[GeminiService] = None


@asynccontextmanager
async def lifespan(app: FastAPI):
    """Application lifespan manager for startup/shutdown events"""
    global delay_predictor, gemini_service
    
    logger.info("Starting LogiStream AI Service...")
    settings = get_settings()
    
    # Initialize services
    delay_predictor = DelayPredictor(confidence_threshold=settings.confidence_threshold)
    gemini_service = GeminiService()
    
    logger.info(f"Confidence threshold: {settings.confidence_threshold}")
    logger.info(f"Gemini configured: {gemini_service.is_configured()}")
    logger.info("AI Service started successfully")
    
    yield
    
    logger.info("Shutting down LogiStream AI Service...")


# Create FastAPI application
app = FastAPI(
    title="LogiStream AI Service",
    description="AI-powered prediction service for real-time logistics delay forecasting",
    version="1.0.0",
    lifespan=lifespan
)

# Add CORS middleware
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


# Add exception handler for validation errors
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request, exc):
    errors = []
    for err in exc.errors():
        errors.append({
            "loc": err.get("loc", []),
            "msg": str(err.get("msg", "")),
            "type": str(err.get("type", ""))
        })
    logger.error(f"Validation error: {errors}")
    return JSONResponse(
        status_code=422,
        content={"detail": errors}
    )


@app.post(
    "/predict",
    response_model=PredictionResponse,
    summary="Generate delay prediction",
    description="Analyze enriched vehicle and weather data to predict logistics delays"
)
async def predict(request: EnrichedDataRequest) -> PredictionResponse:
    """
    Receive enriched data from Spring service and generate delay predictions.
    
    The prediction is considered valid only if confidence >= 0.85
    """
    start_time = time.time()
    settings = get_settings()
    
    logger.info(f"Received prediction request: {request.request_id}")
    logger.info(f"Vehicles: {len(request.vehicles)}, Region: {request.region}")
    
    try:
        # Run delay prediction
        prediction, confidence = delay_predictor.predict(
            vehicles=request.vehicles,
            weather=request.weather
        )
        
        # Determine if prediction is valid based on confidence threshold
        prediction_valid = confidence >= settings.confidence_threshold
        
        # Generate AI recommendations
        recommendations, gemini_analysis = await gemini_service.generate_recommendations(
            prediction=prediction,
            weather=request.weather,
            vehicle_count=len(request.vehicles),
            region=request.region
        )
        
        processing_time = int((time.time() - start_time) * 1000)
        
        response = PredictionResponse(
            request_id=request.request_id,
            prediction_valid=prediction_valid,
            confidence_score=round(confidence, 4),
            delay_prediction=prediction,
            recommendations=recommendations,
            gemini_analysis=gemini_analysis,
            processing_time_ms=processing_time,
            timestamp=datetime.utcnow()
        )
        
        logger.info(
            f"Prediction completed for {request.request_id}: "
            f"valid={prediction_valid}, confidence={confidence:.2f}, "
            f"delay={prediction.predicted_delay_minutes}min, "
            f"processing_time={processing_time}ms"
        )
        
        # Log detailed results for monitoring
        _log_prediction_details(response)
        
        return response
        
    except ValidationError as e:
        logger.error(f"Validation error: {e}")
        raise HTTPException(
            status_code=status.HTTP_422_UNPROCESSABLE_ENTITY,
            detail=f"Invalid request data: {str(e)}"
        )
    except Exception as e:
        logger.error(f"Prediction error: {e}", exc_info=True)
        
        # Return error response instead of raising exception
        processing_time = int((time.time() - start_time) * 1000)
        return PredictionResponse(
            request_id=request.request_id,
            prediction_valid=False,
            confidence_score=0.0,
            delay_prediction=DelayPrediction(
                predicted_delay_minutes=0,
                delay_probability=0.0,
                severity="UNKNOWN",
                affected_vehicles=[],
                primary_cause="Error during prediction"
            ),
            recommendations=["An error occurred during prediction. Please try again."],
            gemini_analysis=None,
            processing_time_ms=processing_time,
            timestamp=datetime.utcnow(),
            error_message=str(e)
        )


@app.get(
    "/health",
    response_model=HealthResponse,
    summary="Health check",
    description="Check if the AI service is running and Gemini is configured"
)
async def health() -> HealthResponse:
    """Health check endpoint"""
    return HealthResponse(
        status="UP",
        service="LogiStream AI Service",
        gemini_configured=gemini_service.is_configured() if gemini_service else False
    )


@app.get(
    "/",
    summary="Root endpoint",
    description="Welcome message and service information"
)
async def root():
    """Root endpoint with service info"""
    return {
        "service": "LogiStream AI Service",
        "version": "1.0.0",
        "status": "running",
        "endpoints": {
            "predict": "POST /predict - Generate delay predictions",
            "health": "GET /health - Health check"
        }
    }


def _log_prediction_details(response: PredictionResponse):
    """Log detailed prediction results for monitoring"""
    logger.info("=" * 60)
    logger.info("PREDICTION RESULT")
    logger.info("=" * 60)
    logger.info(f"Request ID: {response.request_id}")
    logger.info(f"Valid: {response.prediction_valid} | Confidence: {response.confidence_score:.2%}")
    
    dp = response.delay_prediction
    logger.info(f"Delay: {dp.predicted_delay_minutes} min | Probability: {dp.delay_probability:.1%}")
    logger.info(f"Severity: {dp.severity} | Cause: {dp.primary_cause}")
    
    if dp.affected_vehicles:
        logger.info(f"Affected Vehicles: {', '.join(dp.affected_vehicles[:5])}")
    
    if response.recommendations:
        logger.info("Recommendations:")
        for i, rec in enumerate(response.recommendations[:3], 1):
            logger.info(f"  {i}. {rec[:80]}...")
    
    logger.info(f"Processing Time: {response.processing_time_ms}ms")
    logger.info("=" * 60)


if __name__ == "__main__":
    import uvicorn
    settings = get_settings()
    uvicorn.run(
        "main:app",
        host=settings.host,
        port=settings.port,
        reload=settings.debug
    )
