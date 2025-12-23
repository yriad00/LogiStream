import { Component, OnInit, OnDestroy, AfterViewInit, ElementRef, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Subscription } from 'rxjs';
import * as L from 'leaflet';
import { LucideAngularModule, AlertTriangle, MapPin, Activity, Wifi, WifiOff, Zap, Truck, Clock, Wind } from 'lucide-angular';
import { LogisticsService, VehicleData, StreamStatus } from '../../services/logistics.service';

// Fix Leaflet default icon path issue
delete (L.Icon.Default.prototype as any)._getIconUrl;
L.Icon.Default.mergeOptions({
    iconRetinaUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/images/marker-icon-2x.png',
    iconUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/images/marker-icon.png',
    shadowUrl: 'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/images/marker-shadow.png',
});

@Component({
    selector: 'app-dashboard',
    standalone: true,
    imports: [CommonModule, LucideAngularModule],
    templateUrl: './dashboard.component.html',
    styleUrls: ['./dashboard.component.css']
})
export class DashboardComponent implements OnInit, AfterViewInit, OnDestroy {
    @ViewChild('mapContainer') mapContainer!: ElementRef;

    // Lucide icons
    readonly AlertTriangle = AlertTriangle;
    readonly MapPin = MapPin;
    readonly Activity = Activity;
    readonly Wifi = Wifi;
    readonly WifiOff = WifiOff;
    readonly Zap = Zap;
    readonly Truck = Truck;
    readonly Clock = Clock;
    readonly Wind = Wind;

    // Map
    private map!: L.Map;
    private markers = new Map<string, L.CircleMarker>();

    // Data
    vehicles: VehicleData[] = [];
    criticalAlerts: VehicleData[] = [];
    streamStatus: StreamStatus = { connected: false, lastUpdate: null, vehicleCount: 0 };

    // Subscriptions
    private vehicleSub?: Subscription;
    private statusSub?: Subscription;

    constructor(private logisticsService: LogisticsService) { }

    ngOnInit(): void {
        // Subscribe to stream status
        this.statusSub = this.logisticsService.getStreamStatus().subscribe(status => {
            this.streamStatus = status;
        });

        // Subscribe to vehicle stream
        this.vehicleSub = this.logisticsService.getVehicleStream().subscribe(vehicle => {
            this.handleVehicleUpdate(vehicle);
        });
    }

    ngAfterViewInit(): void {
        this.initMap();
    }

    ngOnDestroy(): void {
        this.vehicleSub?.unsubscribe();
        this.statusSub?.unsubscribe();
        this.logisticsService.disconnect();
        if (this.map) {
            this.map.remove();
        }
    }

    /**
     * Initialize Leaflet map.
     */
    private initMap(): void {
        this.map = L.map(this.mapContainer.nativeElement, {
            center: [48.8566, 2.3522], // Paris
            zoom: 5,
            zoomControl: true
        });

        // Dark theme tile layer
        L.tileLayer('https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png', {
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OSM</a> &copy; <a href="https://carto.com/">CARTO</a>',
            subdomains: 'abcd',
            maxZoom: 19
        }).addTo(this.map);
    }

    /**
     * Handle incoming vehicle updates.
     */
    private handleVehicleUpdate(vehicle: VehicleData): void {
        // Update vehicles list (keep last 50)
        const existingIndex = this.vehicles.findIndex(v => v.vehicle_id === vehicle.vehicle_id);
        if (existingIndex >= 0) {
            this.vehicles[existingIndex] = vehicle;
        } else {
            this.vehicles.unshift(vehicle);
            if (this.vehicles.length > 50) {
                this.vehicles.pop();
            }
        }

        // Update critical alerts (only keep vehicles with AI recommendations)
        if (vehicle.ai_recommendation) {
            const alertIndex = this.criticalAlerts.findIndex(v => v.vehicle_id === vehicle.vehicle_id);
            if (alertIndex >= 0) {
                this.criticalAlerts[alertIndex] = vehicle;
            } else {
                this.criticalAlerts.unshift(vehicle);
            }
        }

        // Update map marker
        this.updateMarker(vehicle);
    }

    /**
     * Update or create marker on the map.
     */
    private updateMarker(vehicle: VehicleData): void {
        const isDelayed = vehicle.delay > 0;
        const isCritical = !!vehicle.ai_recommendation;

        // Determine marker color
        let color = '#10B981'; // Green - normal
        if (isCritical) {
            color = '#EF4444'; // Red - critical
        } else if (isDelayed) {
            color = '#F59E0B'; // Yellow - delayed
        }

        // Remove existing marker
        if (this.markers.has(vehicle.vehicle_id)) {
            const existingMarker = this.markers.get(vehicle.vehicle_id)!;
            this.map.removeLayer(existingMarker);
        }

        // Create new marker
        const marker = L.circleMarker([vehicle.latitude, vehicle.longitude], {
            radius: isCritical ? 12 : 8,
            fillColor: color,
            color: '#ffffff',
            weight: 2,
            opacity: 1,
            fillOpacity: 0.9,
            className: isCritical ? 'pulse-marker' : ''
        }).addTo(this.map);

        // Add popup
        const popupContent = this.createPopupContent(vehicle);
        marker.bindPopup(popupContent);

        // Store marker
        this.markers.set(vehicle.vehicle_id, marker);
    }

    /**
     * Create popup HTML content.
     */
    private createPopupContent(vehicle: VehicleData): string {
        const severityColor = this.getSeverityColor(vehicle.severity || 'NONE');
        return `
      <div class="p-2 min-w-[200px]">
        <h3 class="font-bold text-lg mb-2">${vehicle.callsign || vehicle.vehicle_id}</h3>
        <div class="space-y-1 text-sm">
          <p><strong>ID:</strong> ${vehicle.vehicle_id}</p>
          <p><strong>Status:</strong> <span style="color: ${severityColor}">${vehicle.severity || 'NORMAL'}</span></p>
          <p><strong>Delay:</strong> ${vehicle.delay} min</p>
          ${vehicle.weather_description ? `<p><strong>Weather:</strong> ${vehicle.weather_description}</p>` : ''}
          ${vehicle.velocity ? `<p><strong>Speed:</strong> ${Math.round(vehicle.velocity)} km/h</p>` : ''}
          ${vehicle.ai_recommendation ? `<p class="mt-2 p-2 bg-red-100 text-red-800 rounded"><strong>AI Alert:</strong> ${vehicle.ai_recommendation}</p>` : ''}
        </div>
      </div>
    `;
    }

    /**
     * Get color based on severity.
     */
    getSeverityColor(severity: string): string {
        switch (severity?.toUpperCase()) {
            case 'CRITICAL': return '#EF4444';
            case 'HIGH': return '#F97316';
            case 'MEDIUM': return '#F59E0B';
            case 'LOW': return '#10B981';
            default: return '#6B7280';
        }
    }

    /**
     * Simulate critical scenario for testing.
     */
    simulateCriticalScenario(): void {
        this.logisticsService.injectMockData({
            vehicle_id: 'TEST-99',
            callsign: 'CRITICAL-TEST',
            latitude: 48.8566 + (Math.random() - 0.5) * 2,
            longitude: 2.3522 + (Math.random() - 0.5) * 2,
            delay: 56,
            delay_probability: 0.9,
            severity: 'CRITICAL',
            weather_code: 95,
            weather_description: 'Thunderstorm with high winds',
            ai_recommendation: 'URGENT: Pull over immediately due to high winds. Current wind speed exceeds safe operating limits.'
        });
    }

    /**
     * Clear all alerts.
     */
    clearAlerts(): void {
        this.criticalAlerts = [];
    }

    /**
     * Format timestamp for display.
     */
    formatTime(timestamp: string): string {
        try {
            const date = new Date(timestamp);
            return date.toLocaleTimeString('en-US', {
                hour: '2-digit',
                minute: '2-digit',
                second: '2-digit'
            });
        } catch {
            return 'N/A';
        }
    }

    /**
     * Get weather icon based on code.
     */
    getWeatherIcon(code: number | undefined): string {
        if (!code) return '☀️';
        if (code >= 95) return '⛈️';
        if (code >= 80) return '🌧️';
        if (code >= 71) return '🌨️';
        if (code >= 61) return '🌧️';
        if (code >= 51) return '🌦️';
        if (code >= 45) return '🌫️';
        if (code >= 3) return '☁️';
        if (code >= 1) return '⛅';
        return '☀️';
    }
}
