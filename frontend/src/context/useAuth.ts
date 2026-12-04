import { createContext, useContext } from 'react';
import type { LoginRequest, RegisterRequest } from '../types/Auth';

// The auth context object and its hook live apart from AuthProvider (AuthContext.tsx) because Vite's
// Fast Refresh can only hot-swap a .tsx file whose exports are all components. Mixing in a context or
// a hook turns every edit to that file into a full page reload (eslint: react-refresh/only-export-components).

export interface AuthContextType {
    username: string | null;
    token: string | null;
    register: (request: RegisterRequest) => Promise<void>;
    login: (request: LoginRequest) => Promise<void>;
    logout: () => void;
}

export const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function useAuth() {
    const context = useContext(AuthContext);
    if (context === undefined) {
        throw new Error('useAuth must be used within an AuthProvider');
    }
    return context;
}
