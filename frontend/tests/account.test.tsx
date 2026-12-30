import { screen, waitFor } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { readSession } from '../src/api/session';
import { calls, heading, server, signedIn, visit } from './helpers';

describe('accounts', () => {
  it('refuses a wrong password without saying which part was wrong', async () => {
    const { user } = visit('/login');
    await user.type(await screen.findByLabelText('Username'), 'tester');
    await user.type(screen.getByLabelText('Password'), 'not-this-one');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('That username and password do not match.')).toBeInTheDocument();
    expect(screen.getByLabelText('Password')).toHaveValue('');
    expect(readSession()).toBeNull();
  });
  it('checks a registration before sending it', async () => {
    const { user } = visit('/register');
    await user.click(await screen.findByRole('button', { name: 'Create account' }));
    expect(screen.getByText('Enter your username.')).toBeInTheDocument();
    expect(screen.getByLabelText(/^Username/)).toHaveFocus();
    await user.type(screen.getByLabelText(/^Username/), 'newcook');
    await user.type(screen.getByLabelText(/^Password(?! again)/), 'long-enough-1');
    await user.type(screen.getByLabelText(/^Password again/), 'something-else');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(screen.getByText('The two passwords are not the same.')).toBeInTheDocument();
    expect(calls('POST /register')).toBe(0);
  });
  it('registers, signs in and opens the account', async () => {
    const { user, at } = visit('/register');
    await user.type(await screen.findByLabelText('Username'), 'newcook');
    await user.type(screen.getByLabelText('Password'), 'long-enough-1');
    await user.type(screen.getByLabelText('Password again'), 'long-enough-1');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    await waitFor(() => expect(at()).toBe('/account'));
    expect(await heading('newcook')).toBeInTheDocument();
  });
  it('says when a username is taken', async () => {
    const { user } = visit('/register');
    await user.type(await screen.findByLabelText('Username'), 'tester');
    await user.type(screen.getByLabelText('Password'), 'long-enough-1');
    await user.type(screen.getByLabelText('Password again'), 'long-enough-1');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText(/username is taken/)).toBeInTheDocument();
  });
  it('sends visitors to sign in and back again', async () => {
    const { user, at } = visit('/checkout');
    await user.type(await screen.findByLabelText('Username'), 'tester');
    await user.type(screen.getByLabelText('Password'), 'test-only-pass');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    await waitFor(() => expect(at()).toBe('/checkout'));
  });
  it('never follows an address outside the shop after signing in', async () => {
    signedIn();
    const { router, at } = visit('/');
    await router.navigate('/login', { state: { from: '//evil.example' } });
    await waitFor(() => expect(at()).toBe('/account'));
  });
  it('ends the session when the store refuses the token', async () => {
    signedIn();
    const { at } = visit('/');
    server.users.clear();
    const { router } = visit('/account');
    await waitFor(() => expect(router.state.location.pathname).toBe('/login'));
    expect((await screen.findAllByText(/session has ended/)).length).toBeGreaterThan(0);
    expect(readSession()).toBeNull();
    expect(at()).toBe('/');
  });
  it('shows and saves the profile', async () => {
    const me = signedIn();
    const { user } = visit('/account');
    const city = await screen.findByLabelText('City');
    await user.clear(city);
    await user.type(city, 'Seattle');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    expect(await screen.findByText('Saved.')).toBeInTheDocument();
    expect(me.profile.city).toBe('Seattle');
  });
  it('signs out and leaves nothing behind', async () => {
    signedIn();
    const { user, at } = visit('/account');
    await user.click(await screen.findByRole('button', { name: 'Sign out' }));
    await waitFor(() => expect(at()).toBe('/'));
    expect(readSession()).toBeNull();
  });
});
