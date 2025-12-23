import { Injectable, NgZone } from '@angular/core';
import { Observable, Subject, BehaviorSubject } from 'rxjs';

export interface VehicleData {
    vehicle_id: string;
    callsign?: string;
    latitude: number;
    longitude: number;
    velocity?: number;
    altitude?: number;
    delay: number;
    delay_probability?: number;
    severity?: string;
    weather_code?: number;
    weather_description?: string;
    ai_recommendation?: string;
    timestamp: string;
    on_ground?: boolean;
}

export interface StreamStatus {
    connected: boolean;
    lastUpdate: Date | null;
    vehicleCount: number;
    errorMessage?: string;
}

@Injectable({
    providedIn: 'root'
})
export class LogisticsService {
    private eventSource: EventSource | null = null;
    private vehicleSubject = new Subject<VehicleData>();
    private statusSubject = new BehaviorSubject<StreamStatus>({
        connected: false,
        lastUpdate: null,
        vehicleCount: 0
    });

    private reconnectAttempts = 0;
    private maxReconnectAttempts = 5;
    private reconnectDelay = 3000;
    private vehicles = new Map<string, VehicleData>();

    constructor(private ngZone: NgZone) { }

    /**
     * Get the vehicle data stream as an Observable.
     * Connects to the backend SSE endpoint and wraps EventSource in NgZone.
     */
    getVehicleStream(): Observable<VehicleData> {
        if (!this.eventSource) {
            this.connect();
        }
        return this.vehicleSubject.asObservable();
    }

    /**
     * Get the connection status as an Observable.
     */
    getStreamStatus(): Observable<StreamStatus> {
        return this.statusSubject.asObservable();
    }

    /**
     * Get all current vehicles as a Map.
     */
    getAllVehicles(): Map<string, VehicleData> {
        return this.vehicles;
    }

    /**
     * Inject mock data for testing (simulates critical scenario).
     */
    injectMockData(data: Partial<VehicleData>): void {
        const mockVehicle: VehicleData = {
            vehicle_id: data.vehicle_id || 'TEST-99',
            callsign: data.callsign || 'TEST99',
            latitude: data.latitude || 48.8566,
            longitude: data.longitude || 2.3522,
            velocity: data.velocity || 0,
            altitude: data.altitude || 0,
            delay: data.delay || 56,
            delay_probability: data.delay_probability || 0.9,
            severity: data.severity || 'CRITICAL',
            weather_code: data.weather_code || 95,
            weather_description: data.weather_description || 'Thunderstorm',
            ai_recommendation: data.ai_recommendation || 'URGENT: Pull over immediately due to high winds.',
            timestamp: new Date().toISOString(),
            on_ground: true
        };

        this.ngZone.run(() => {
            this.vehicles.set(mockVehicle.vehicle_id, mockVehicle);
            this.vehicleSubject.next(mockVehicle);
            this.updateStatus({ vehicleCount: this.vehicles.size });
        });
    }

    /**
     * Connect to the SSE endpoint with automatic reconnection.
     */
    private connect(): void {
        const url = 'http://localhost:8080/api/logistream/stream';

        console.log('[LogisticsService] Connecting to SSE:', url);

        this.eventSource = new EventSource(url);

        this.eventSource.onopen = () => {
            this.ngZone.run(() => {
                console.log('[LogisticsService] SSE connection opened');
                this.reconnectAttempts = 0;
                this.updateStatus({ connected: true, errorMessage: undefined });
            });
        };

        this.eventSource.onmessage = (event) => {
            this.ngZone.run(() => {
                try {
                    const data = JSON.parse(event.data) as VehicleData;

                    // Update vehicle in map
                    this.vehicles.set(data.vehicle_id, data);

                    // Emit to subscribers
                    this.vehicleSubject.next(data);

                    // Update status
                    this.updateStatus({
                        lastUpdate: new Date(),
                        vehicleCount: this.vehicles.size
                    });

                } catch (error) {
                    console.error('[LogisticsService] Error parsing SSE data:', error);
                }
            });
        };

        this.eventSource.onerror = (error) => {
            this.ngZone.run(() => {
                console.error('[LogisticsService] SSE error:', error);
                this.updateStatus({
                    connected: false,
                    errorMessage: 'Connection lost. Reconnecting...'
                });

                // Close the connection
                if (this.eventSource) {
                    this.eventSource.close();
                    this.eventSource = null;
                }

                // Attempt reconnection
                this.attemptReconnect();
            });
        };
    }

    /**
     * Attempt to reconnect with exponential backoff.
     */
    private attemptReconnect(): void {
        if (this.reconnectAttempts >= this.maxReconnectAttempts) {
            console.error('[LogisticsService] Max reconnection attempts reached');
            this.updateStatus({
                errorMessage: 'Unable to connect. Please check if the backend is running.'
            });
            return;
        }

        this.reconnectAttempts++;
        const delay = this.reconnectDelay * Math.pow(1.5, this.reconnectAttempts - 1);

        console.log(`[LogisticsService] Reconnecting in ${delay}ms (attempt ${this.reconnectAttempts})`);

        setTimeout(() => {
            this.connect();
        }, delay);
    }

    /**
     * Update the status subject.
     */
    private updateStatus(update: Partial<StreamStatus>): void {
        const current = this.statusSubject.value;
        this.statusSubject.next({ ...current, ...update });
    }

    /**
     * Disconnect from the SSE stream.
     */
    disconnect(): void {
        if (this.eventSource) {
            this.eventSource.close();
            this.eventSource = null;
            this.updateStatus({ connected: false });
        }
    }

    /**
     * Clear all vehicles (for testing/reset).
     */
    clearVehicles(): void {
        this.vehicles.clear();
        this.updateStatus({ vehicleCount: 0 });
    }
}
