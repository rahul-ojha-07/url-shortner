import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { UrlShortenerService, AnalyticsResponse } from '../../services/url-shortener.service';

@Component({
  selector: 'app-analytics',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './analytics.component.html',
  styleUrl: './analytics.component.css'
})
export class AnalyticsComponent {
  shortKey: string = '';
  analytics: AnalyticsResponse | null = null;
  loading: boolean = false;
  error: string = '';

  constructor(private urlService: UrlShortenerService) { }

  lookupAnalytics() {
    if (!this.shortKey) return;

    this.loading = true;
    this.error = '';
    this.analytics = null;

    this.urlService.getAnalytics(this.shortKey).subscribe({
      next: (data) => {
        this.analytics = data;
        this.loading = false;
      },
      error: (err) => {
        this.error = 'Analytics not found or error fetching data.';
        this.loading = false;
        console.error(err);
      }
    });
  }
}
