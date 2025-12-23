"""
Configuration settings for the AI Service
Uses pydantic-settings for environment variable management
"""

from pydantic_settings import BaseSettings
from functools import lru_cache


class Settings(BaseSettings):
    """Application settings loaded from environment variables"""
    
    # API Keys
    gemini_api_key: str = "AIzaSyCGf4FFb44xswJX7_bw3CMtk4rBDAB8Mek"
    
    # Service Configuration
    app_name: str = "LogiStream AI Service"
    debug: bool = False
    host: str = "0.0.0.0"
    port: int = 8000
    
    # Prediction Configuration
    confidence_threshold: float = 0.85
    
    # Gemini Configuration
    gemini_model: str = "gemini-flash-latest"
    max_tokens: int = 1024
    
    class Config:
        env_file = ".env"
        env_file_encoding = "utf-8"


@lru_cache()
def get_settings() -> Settings:
    """Get cached settings instance"""
    return Settings()
