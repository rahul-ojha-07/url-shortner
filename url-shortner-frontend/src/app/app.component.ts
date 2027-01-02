import { IconComponent } from './icon.component';
import { Component, OnInit, DestroyRef, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from './services/auth.service';
import { Observable } from 'rxjs';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [IconComponent, CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.component.html'
})
export class AppComponent implements OnInit {
  isDark = false;
  isLoggedIn$: Observable<boolean>;

  constructor(private authService: AuthService) {
    this.isLoggedIn$ = this.authService.isLoggedIn$;
  }

  private readonly destroyRef = inject(DestroyRef);

  ngOnInit() {
    const system = window.matchMedia('(prefers-color-scheme: dark)');
    const sync = () => {
      const saved = localStorage.getItem('theme');
      this.applyTheme(saved === 'dark' || (saved !== 'light' && system.matches));
    };
    sync();
    system.addEventListener('change', sync);
    this.destroyRef.onDestroy(() => system.removeEventListener('change', sync));
  }

  toggleTheme() {
    this.applyTheme(!this.isDark);
    localStorage.setItem('theme', this.isDark ? 'dark' : 'light');
  }

  private applyTheme(dark: boolean) {
    this.isDark = dark;
    document.documentElement.classList.toggle('dark', dark);
  }

  logout() {
    this.authService.logout();
  }
}
