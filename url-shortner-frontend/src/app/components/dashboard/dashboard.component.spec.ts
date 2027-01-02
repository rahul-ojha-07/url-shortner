import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AppConfigService } from '../../services/app-config.service';
import { DashboardComponent } from './dashboard.component';

describe('DashboardComponent', () => {
  const apiUrl = 'https://api.example.org';
  const list = apiUrl + '/api/my-urls';
  const link = {
    shortKey: 'AbC', destinationUrl: 'https://old.example.org', active: true,
    deleted: false, createdAt: '2025-03-01T12:00:00Z', clickCount: 18, expiresAt: null
  };
  let fixture: ComponentFixture<DashboardComponent>;
  let http: HttpTestingController;
  let view: HTMLElement;

  beforeEach(async () => {
    TestBed.configureTestingModule({
      imports: [DashboardComponent, HttpClientTestingModule],
      providers: [provideRouter([]), { provide: AppConfigService, useValue: { apiUrl } }]
    });
    http = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(DashboardComponent);
    view = fixture.nativeElement;
    fixture.detectChanges();
    await fixture.whenStable();
  });

  afterEach(() => http.verify());

  function page(content: object[], totalPages = 1) {
    const request = http.expectOne(req => req.method === 'GET' && req.url === list);
    request.flush({ content, totalPages, totalElements: content.length + Math.max(0, totalPages - 1) * 10 });
    fixture.detectChanges();
    return request.request.params;
  }

  function button(label: string) {
    return Array.from(view.querySelectorAll('button')).find(b => b.textContent?.trim() === label)!;
  }

  function click(label: string) {
    button(label).click();
    fixture.detectChanges();
  }

  function input(selector: string, value: string) {
    const control = view.querySelector<HTMLInputElement>(selector)!;
    control.value = value;
    control.dispatchEvent(new Event('input'));
    fixture.detectChanges();
  }

  function patch(body: object) {
    const req = http.expectOne(list + '/AbC');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual(body);
    req.flush(null, { status: 204, statusText: 'No Content' });
  }

  it('replaces busy placeholders on error, empty results and success', () => {
    expect(view.querySelector('[aria-busy=true] .skeleton')).toBeTruthy();
    http.expectOne(req => req.url === list).flush({}, { status: 500, statusText: 'Error' });
    fixture.detectChanges();
    expect(view.querySelector('.skeleton')).toBeNull();
    click('Retry');
    expect(view.querySelector('[aria-busy=true] .skeleton')).toBeTruthy();
    page([], 0);
    expect(view.textContent).toContain('No links yet');
    expect(view.querySelector('.skeleton')).toBeNull();
    click('Search');
    page([link]);
    expect(view.querySelector('article')).toBeTruthy();
    expect(view.querySelector('.skeleton')).toBeNull();
  });

  it('renders a local icon without exposing private destination data', () => {
    const destinationUrl = 'https://example.org/private?token=secret#fragment';
    page([{ ...link, destinationUrl }, { ...link, destinationUrl: 'invalid' }]);
    expect(view.querySelectorAll('article p svg').length).toBe(2);
    expect(view.querySelector('article [src], article [srcset], article image')).toBeNull();
    expect(view.textContent).toContain(destinationUrl);
  });

  it('links each Analyze action to its own short code', () => {
    page([link, { ...link, shortKey: 'GUqrRhf' }]);
    const actions = Array.from(view.querySelectorAll('a')).filter(a => a.textContent?.trim() === 'Analyze');
    expect(actions.map(a => a.getAttribute('href'))).toEqual([
      '/analytics?shortKey=AbC', '/analytics?shortKey=GUqrRhf'
    ]);
  });

  it('requests pages, resets on search and sorts empty results on the server', () => {
    const first = page([link], 2);
    expect(first.get('page')).toBe('0');
    expect(first.get('size')).toBe('10');
    expect(button('Previous').disabled).toBeTrue();
    click('Next');
    expect(page([link], 2).get('page')).toBe('1');
    expect(button('Next').disabled).toBeTrue();
    input('input[type=search]', '  docs&more  ');
    click('Search');
    const query = page([], 0);
    expect(query.get('page')).toBe('0');
    expect(query.get('search')).toBe('docs&more');
    expect(view.textContent).toContain('No matching links');
    const sort = view.querySelector<HTMLSelectElement>('select')!;
    sort.value = 'clickCount';
    sort.dispatchEvent(new Event('change'));
    expect(page([link]).get('sort')).toBe('clickCount');
  });

  it('edits only the destination and keeps the original key', async () => {
    page([link]);
    click('Edit');
    await fixture.whenStable();
    input('input[type=url]', 'https://new.example.org/path');
    click('Save');
    patch({ url: 'https://new.example.org/path' });
    page([{ ...link, destinationUrl: 'https://new.example.org/path' }]);
    expect(view.textContent).toContain('https://new.example.org/path');
    expect(view.textContent).toContain('/AbC');
  });

  it('keeps an edit available after a validation error', async () => {
    page([link]);
    click('Edit');
    await fixture.whenStable();
    input('input[type=url]', 'https://new.example.org');
    click('Save');
    http.expectOne(list + '/AbC').flush({ fields: { url: 'Check your URL.' } }, { status: 400, statusText: 'Bad Request' });
    fixture.detectChanges();
    expect(view.querySelector('[role=alert]')?.textContent).toContain('Check your URL.');
    expect(button('Save').disabled).toBeFalse();
  });

  it('pauses, resumes and restores a deleted link after confirmation', () => {
    page([link]);
    click('Pause');
    http.expectNone(list + '/AbC');
    click('Confirm pause');
    patch({ active: false });
    page([{ ...link, active: false }]);
    click('Resume');
    patch({ active: true });
    page([link]);
    click('Delete');
    http.expectNone(list + '/AbC');
    expect(view.querySelector('#confirmation')?.textContent).toContain('/AbC');
    button('Cancel').dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }));
    fixture.detectChanges();
    expect(document.activeElement).toBe(button('Delete'));
    click('Delete');
    click('Cancel');
    http.expectNone(list + '/AbC');
    click('Delete');
    button('Confirm delete').click();
    button('Confirm delete').click();
    fixture.detectChanges();
    patch({ deleted: true });
    page([{ ...link, deleted: true }]);
    expect(button('Edit')).toBeUndefined();
    click('Restore');
    patch({ deleted: false });
    page([link]);
    expect(button('Pause')).toBeDefined();
  });

  it('identifies expired links and does not offer to resume them', () => {
    page([{ ...link, expiresAt: '2020-01-01T00:00:00Z', active: false }]);
    expect(view.textContent).toContain('Expired');
    expect(button('Resume')).toBeUndefined();
  });
});
