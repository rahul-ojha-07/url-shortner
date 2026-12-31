import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { UrlShortenerService, AnalyticsResponse } from '../../services/url-shortener.service';

@Component({
  selector: 'app-analytics',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './analytics.component.html',
  styleUrl: './analytics.component.css'
})
export class AnalyticsComponent {
  shortKey: string = '';
  analytics: AnalyticsResponse | null = null;
  loading: boolean = false;
  error: string = '';
  signInRequired = false;

  constructor(private urlService: UrlShortenerService) { }

  lookupAnalytics() {
    if (!this.shortKey || this.loading) return;

    this.loading = true;
    this.error = '';
    this.signInRequired = false;
    this.analytics = null;

    this.urlService.getAnalytics(this.shortKey).subscribe({
      next: (data) => {
        this.analytics = data;
        this.loading = false;
      },
      error: ({ status }: HttpErrorResponse) => {
        this.signInRequired = status === 401;
        if (this.signInRequired) {
          this.error = 'to view analytics for your links.';
        } else if (status === 403 || status === 404) {
          this.error = 'Analytics unavailable. Check the code and use one of your own links.';
        } else {
          this.error = 'Unable to load analytics. Please try again.';
        }
        this.loading = false;
      }
    });
  }
}
