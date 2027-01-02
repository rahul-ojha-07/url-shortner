import { Component, OnInit, DestroyRef, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';
import { AuthService } from './services/auth.service';
import { Observable } from 'rxjs';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="min-h-screen bg-gray-50 dark:bg-gray-900 transition-colors duration-300 font-sans flex flex-col">
      <!-- Navbar -->
      <nav class="bg-white dark:bg-gray-800 shadow-sm border-b border-gray-100 dark:border-gray-700 sticky top-0 z-50 transition-colors duration-300">
        <div class="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8">
          <div class="flex justify-between h-16">
            <div class="flex items-center">
              <a routerLink="/" class="flex-shrink-0 flex items-center">
                <span class="text-xl font-bold bg-clip-text text-transparent bg-gradient-to-r from-blue-600 to-indigo-600 dark:from-blue-400 dark:to-indigo-400">
                  URL Shortener
                </span>
              </a>
              <div class="hidden sm:ml-8 sm:flex sm:space-x-8">
                <a 
                  routerLink="/" 
                  routerLinkActive="border-blue-500 text-gray-900 dark:text-white" 
                  [routerLinkActiveOptions]="{exact: true}"
                  class="border-transparent text-gray-600 dark:text-gray-400 hover:border-gray-300 hover:text-gray-700 dark:hover:text-gray-300 inline-flex items-center px-1 pt-1 border-b-2 text-sm font-medium transition-colors"
                >
                  Shorten
                </a>
                <a 
                  routerLink="/analytics" 
                  routerLinkActive="border-blue-500 text-gray-900 dark:text-white"
                  class="border-transparent text-gray-600 dark:text-gray-400 hover:border-gray-300 hover:text-gray-700 dark:hover:text-gray-300 inline-flex items-center px-1 pt-1 border-b-2 text-sm font-medium transition-colors"
                >
                  Analytics
                </a>
                <ng-container *ngIf="isLoggedIn$ | async">
                  <a 
                    routerLink="/dashboard" 
                    routerLinkActive="border-blue-500 text-gray-900 dark:text-white"
                    class="border-transparent text-gray-600 dark:text-gray-400 hover:border-gray-300 hover:text-gray-700 dark:hover:text-gray-300 inline-flex items-center px-1 pt-1 border-b-2 text-sm font-medium transition-colors"
                  >
                    Dashboard
                  </a>
                </ng-container>
              </div>
            </div>
            
            <div class="flex items-center gap-4">
              <!-- Auth Buttons -->
              <ng-container *ngIf="isLoggedIn$ | async; else guestLinks">
                 <button 
                  (click)="logout()" 
                  class="text-sm font-medium text-gray-600 dark:text-gray-400 hover:text-gray-900 dark:hover:text-white transition-colors"
                >
                  Logout
                </button>
              </ng-container>
              <ng-template #guestLinks>
                <div class="hidden sm:flex items-center gap-4">
                  <a routerLink="/login" class="text-sm font-medium text-gray-600 dark:text-gray-400 hover:text-gray-900 dark:hover:text-white transition-colors">Login</a>
                  <a routerLink="/register" class="bg-blue-600 hover:bg-blue-700 text-white text-sm font-medium py-2 px-4 rounded-lg transition-colors shadow-sm">Get Started</a>
                </div>
              </ng-template>

              <!-- Dark Mode Toggle -->
              <button 
                (click)="toggleTheme()" 
                class="p-2 rounded-lg text-gray-600 dark:text-gray-400 hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
                [attr.aria-label]="isDark ? 'Switch to light mode' : 'Switch to dark mode'"
              >
                <svg *ngIf="isDark" xmlns="http://www.w3.org/2000/svg" class="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                  <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 3v1m0 16v1m9-9h-1M4 12H3m15.364 6.364l-.707-.707M6.343 6.343l-.707-.707m12.728 0l-.707.707M6.343 17.657l-.707.707M16 12a4 4 0 11-8 0 4 4 0 018 0z" />
                </svg>
                <svg *ngIf="!isDark" xmlns="http://www.w3.org/2000/svg" class="h-5 w-5" fill="none" viewBox="0 0 24 24" stroke="currentColor">
                  <path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M20.354 15.354A9 9 0 018.646 3.646 9.003 9.003 0 0012 21a9.003 9.003 0 008.354-5.646z" />
                </svg>
              </button>
            </div>
          </div>
        </div>
        
        <!-- Mobile menu -->
        <div class="sm:hidden border-t border-gray-100 dark:border-gray-700 flex flex-col py-2 px-4 space-y-2">
           <a routerLink="/" routerLinkActive="text-blue-600 dark:text-blue-400" [routerLinkActiveOptions]="{exact: true}" class="text-sm font-medium text-gray-600 dark:text-gray-400 p-2 block">Shorten</a>
           <a routerLink="/analytics" routerLinkActive="text-blue-600 dark:text-blue-400" class="text-sm font-medium text-gray-600 dark:text-gray-400 p-2 block">Analytics</a>
           <ng-container *ngIf="isLoggedIn$ | async">
              <a routerLink="/dashboard" routerLinkActive="text-blue-600 dark:text-blue-400" class="text-sm font-medium text-gray-600 dark:text-gray-400 p-2 block">Dashboard</a>
           </ng-container>
           <div class="border-t border-gray-100 dark:border-gray-700 pt-2 flex flex-col gap-2">
             <ng-container *ngIf="isLoggedIn$ | async; else mobileGuestLinks">
                <button (click)="logout()" class="text-left text-sm font-medium text-gray-600 dark:text-gray-400 p-2 block">Logout</button>
             </ng-container>
             <ng-template #mobileGuestLinks>
                <a routerLink="/login" class="text-sm font-medium text-gray-600 dark:text-gray-400 p-2 block">Login</a>
                <a routerLink="/register" class="text-sm font-medium text-blue-600 dark:text-blue-400 p-2 block font-bold">Register</a>
             </ng-template>
           </div>
        </div>
      </nav>

      <!-- Main Content -->
      <main class="flex-grow max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 py-10 w-full animate-fade-in">
         <router-outlet></router-outlet>
      </main>
      
      <!-- Footer -->
      <footer class="bg-white dark:bg-gray-800 border-t border-gray-100 dark:border-gray-700 py-6">
        <div class="max-w-5xl mx-auto px-4 text-center text-sm text-gray-600 dark:text-gray-400">
          <p>&copy; 2026 URL Shortener. Built with Angular & Spring Boot.</p>
        </div>
      </footer>
    </div>
  `,
  styleUrls: []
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
