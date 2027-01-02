import { Component, DestroyRef, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../services/api-error';
import { LinkChange, LinkPage, LinkQuery, UrlMapping, UrlShortenerService } from '../../services/url-shortener.service';
import { AppConfigService } from '../../services/app-config.service';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly service = inject(UrlShortenerService);
  readonly apiUrl = inject(AppConfigService).apiUrl;
  readonly query: LinkQuery = { page: 0, size: 10, search: '', sort: 'createdAt', direction: 'desc' };
  result?: LinkPage;
  search = '';
  loading = false;
  saving = false;
  error = '';
  notice = '';
  selectedKey = '';
  action?: 'edit' | 'delete' | 'pause';
  destination = '';
  trigger?: HTMLElement;

  ngOnInit() {
    this.load(0);
  }

  load(page: number) {
    if (this.loading || this.saving) return;
    this.cancel();
    this.loading = true;
    this.query.page = page;
    this.service.getMyUrls(this.query).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: result => {
        this.loading = false;
        if (page > 0 && page >= result.totalPages) {
          this.load(Math.max(0, result.totalPages - 1));
          return;
        }
        this.result = result;
      },
      error: err => {
        this.result = undefined;
        this.error = apiErrorMessage(err, 'Could not load your links. Please try again.');
        this.loading = false;
      }
    });
  }

  applySearch() {
    this.query.search = this.search.trim();
    this.load(0);
  }

  toggleDirection() {
    this.query.direction = this.query.direction === 'asc' ? 'desc' : 'asc';
    this.load(0);
  }

  expired(link: UrlMapping): boolean {
    return !!link.expiresAt && Date.parse(link.expiresAt) <= Date.now();
  }

  select(link: UrlMapping, action: 'edit' | 'delete' | 'pause', event?: Event) {
    this.cancel();
    this.trigger = event?.currentTarget as HTMLElement | undefined;
    this.selectedKey = link.shortKey;
    this.destination = link.destinationUrl;
    this.action = action;
  }

  cancel() {
    this.action = undefined;
    this.selectedKey = '';
    this.error = '';
    this.notice = '';
  }

  update(link: UrlMapping, change: LinkChange) {
    if (this.saving || this.loading) return;
    this.saving = true;
    this.error = '';
    this.service.updateLink(link.shortKey, change).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.saving = false;
        this.load(this.query.page);
      },
      error: err => {
        this.saving = false;
        this.error = apiErrorMessage(err, 'Could not update the link. Please try again.');
      }
    });
  }

  async copyToClipboard(key: string) {
    try {
      await navigator.clipboard.writeText(`${this.apiUrl}/${key}`);
      this.notice = 'Copied /' + key;
    } catch {
      this.notice = 'Copy failed. Select the short URL and copy it manually.';
    }
  }
}
