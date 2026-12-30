import '@testing-library/jest-dom/vitest';
import { cleanup, configure } from '@testing-library/react';
import { afterEach, beforeEach, vi } from 'vitest';
import { clearCache } from '../src/hooks/useQuery';
import { connect } from './helpers';

configure({ asyncUtilTimeout: 4000 });

// Parts of a browser that jsdom does not have.
window.matchMedia = ((query: string) => ({
  matches: query.includes('min-width'),
  media: query,
  addEventListener: () => {},
  removeEventListener: () => {},
})) as unknown as typeof window.matchMedia;
window.scrollTo = () => {};
HTMLDialogElement.prototype.showModal = function () {
  this.open = true;
};
HTMLDialogElement.prototype.close = function () {
  this.open = false;
  this.dispatchEvent(new Event('close'));
};
HTMLMediaElement.prototype.play = () => Promise.resolve();
HTMLMediaElement.prototype.pause = () => {};
// jsdom's AbortSignal is refused by Node's Request, which the router creates.
const NodeRequest = globalThis.Request;
globalThis.Request = class extends NodeRequest {
  constructor(input: RequestInfo | URL, init?: RequestInit) {
    super(input, { ...init, signal: undefined });
  }
};

beforeEach(() => {
  localStorage.clear();
  sessionStorage.clear();
  clearCache();
  connect();
});
afterEach(() => {
  cleanup();
  vi.useRealTimers();
});
