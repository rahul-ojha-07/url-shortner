import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subscription } from 'rxjs';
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

  devices: { label: string; count: number; percent: number }[] = [];

  private request?: Subscription;

  constructor(private urlService: UrlShortenerService, route: ActivatedRoute) {
    route.queryParamMap.pipe(takeUntilDestroyed()).subscribe(params => {
      this.request?.unsubscribe();
      this.loading = false;
      this.shortKey = params.get('shortKey') ?? '';
      this.lookupAnalytics();
    });
  }

  lookupAnalytics() {
    if (this.loading) return;

    this.error = '';
    this.signInRequired = false;
    this.analytics = null;
    if (!this.shortKey) return;
    if (!/^[A-Za-z0-9_-]{1,10}$/.test(this.shortKey)) {
      this.error = 'Enter a valid link code.';
      return;
    }

    this.loading = true;
    this.request = this.urlService.getAnalytics(this.shortKey).subscribe({
      next: (data) => {
        this.analytics = data;
        const counts = new Map(data.deviceCounts?.map(row => [row.device, row.total]));
        const total = data.clickCount;
        const known = ['Mobile', 'Desktop', 'Tablet'].map(label => ({
          label, count: counts.get(label.toUpperCase()) ?? 0
        }));
        const unknown = total - known.reduce((sum, row) => sum + row.count, 0);
        this.devices = [...known, { label: 'Unknown', count: Math.max(0, unknown) }].map(row => ({
          ...row, percent: total ? 100 * row.count / total : 0
        }));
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
