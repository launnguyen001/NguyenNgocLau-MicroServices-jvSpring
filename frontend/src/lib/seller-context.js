"use client";

import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { api } from "@/lib/api";
import { useAuth } from "@/lib/auth-context";

const SellerContext = createContext(null);
const SELECTED_SELLER_KEY = "nnl-marketplace.seller";

function readSelectedSellerId() {
  if (typeof window === "undefined") return null;
  try { return window.localStorage.getItem(SELECTED_SELLER_KEY); }
  catch { return null; }
}

export function SellerProvider({ children }) {
  const { session, ready } = useAuth();
  const [state, setState] = useState({
    loading: true, error: "", memberships: [], sellers: [], seller: null, membership: null,
  });

  const load = useCallback(async () => {
    if (!session?.userId) {
      setState({ loading: false, error: "", memberships: [], sellers: [], seller: null, membership: null });
      return;
    }
    setState(previous => ({ ...previous, loading: true, error: "" }));
    try {
      const memberships = await api.user.get("/me/seller-memberships");
      const active = Array.isArray(memberships) ? memberships : [];
      const storedId = readSelectedSellerId();
      const selected = active.find(item => item.sellerId === storedId) || active[0] || null;
      const sellers = active.map(item => ({
        id: item.sellerId, slug: item.slug, displayName: item.displayName,
        accountStatus: item.accountStatus, verificationStatus: item.verificationStatus,
      }));
      setState({
        loading: false, error: "", memberships: active, sellers,
        seller: selected ? sellers.find(item => item.id === selected.sellerId) : null,
        membership: selected,
      });
    } catch (error) {
      setState({ loading: false, error: error?.message || "Không tải được membership của tài khoản.", memberships: [], sellers: [], seller: null, membership: null });
    }
  }, [session?.userId, session?.accessToken]);

  useEffect(() => { if (ready) load(); }, [ready, load]);

  const selectSeller = useCallback((sellerId) => {
    setState(previous => {
      const membership = previous.memberships.find(item => item.sellerId === sellerId);
      const seller = previous.sellers.find(item => item.id === sellerId);
      if (!membership || !seller) return previous;
      try { window.localStorage.setItem(SELECTED_SELLER_KEY, sellerId); } catch {}
      return { ...previous, seller, membership };
    });
  }, []);

  const value = useMemo(() => ({
    loading: state.loading, error: state.error, sellers: state.sellers,
    seller: state.seller, membership: state.membership,
    role: state.membership?.role || null, sellerId: state.seller?.id || null,
    refresh: load, selectSeller,
  }), [state, load, selectSeller]);

  return <SellerContext.Provider value={value}>{children}</SellerContext.Provider>;
}

export function useSeller() {
  const context = useContext(SellerContext);
  if (!context) throw new Error("useSeller must be used inside SellerProvider");
  return context;
}
