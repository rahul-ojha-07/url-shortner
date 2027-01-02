import { ComponentFixture, TestBed } from '@angular/core/testing';
import { AppComponent } from './app.component';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AuthService } from './services/auth.service';

describe('AppComponent', () => {
  let component: AppComponent;
  let fixture: ComponentFixture<AppComponent>;

  const system = Object.assign(new EventTarget(), { matches: false });
  const previous = localStorage.getItem('theme');
  afterEach(() => {
    if (previous == null) localStorage.removeItem('theme');
    else localStorage.setItem('theme', previous);
    document.documentElement.classList.remove('dark');
  });

  beforeEach(async () => {
    localStorage.removeItem('theme');
    system.matches = false;
    spyOn(window, 'matchMedia').and.returnValue(system as MediaQueryList);
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { isLoggedIn$: of(false) } }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(AppComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('follows system changes until a persistent override is selected', () => {
    system.matches = true;
    system.dispatchEvent(new Event('change'));
    expect(component.isDark).toBeTrue();
    component.toggleTheme();
    expect(localStorage.getItem('theme')).toBe('light');
    system.dispatchEvent(new Event('change'));
    expect(document.documentElement.classList.contains('dark')).toBeFalse();
    const reload = TestBed.createComponent(AppComponent);
    reload.detectChanges();
    expect(reload.componentInstance.isDark).toBeFalse();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('should toggle theme', () => {
    component.isDark = false;
    component.toggleTheme();
    expect(component.isDark).toBeTrue();

    component.toggleTheme();
    expect(component.isDark).toBeFalse();
  });
});
