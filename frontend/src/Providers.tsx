import type { ReactNode } from 'react';
import { AuthProvider } from './state/auth';
import { CartProvider } from './state/cart';
import { KitchenProvider } from './state/kitchen';
import { StudioProvider } from './state/studio';
import { UiProvider } from './state/ui';

export const Providers = ({ children }: { children: ReactNode }) => (
  <AuthProvider>
    <CartProvider>
      <KitchenProvider>
        <StudioProvider>
          <UiProvider>{children}</UiProvider>
        </StudioProvider>
      </KitchenProvider>
    </CartProvider>
  </AuthProvider>
);
