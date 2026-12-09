import { describe, expect, it } from 'vitest';
import { percent, validateImageFile } from './validation';

describe('validateImageFile', () => {
  it('acepta JPG, PNG y WEBP dentro del límite', () => {
    expect(validateImageFile({ name: 'hoja.JPG', type: 'image/jpeg', size: 1000 }, 8)).toBeNull();
    expect(validateImageFile({ name: 'a.png', type: 'image/png', size: 1000 }, 8)).toBeNull();
    expect(validateImageFile({ name: 'a.webp', type: 'image/webp', size: 1000 }, 8)).toBeNull();
  });
  it('rechaza otros formatos, vacíos y archivos grandes', () => {
    expect(validateImageFile({ name: 'a.gif', type: 'image/gif', size: 10 }, 8)).toMatch(/Formato/);
    expect(validateImageFile({ name: 'a.jpg', type: 'application/x-msdownload', size: 10 }, 8)).toMatch(/Formato/);
    expect(validateImageFile({ name: 'a.jpg', type: 'image/jpeg', size: 0 }, 8)).toMatch(/vacío/);
    expect(validateImageFile({ name: 'a.jpg', type: 'image/jpeg', size: 9 * 1024 * 1024 }, 8)).toMatch(/8 MB/);
  });
  it('formatea porcentajes', () => {
    expect(percent(0.856)).toBe('86 %');
    expect(percent(null)).toBe('—');
  });
});
