import { useEffect, useState } from 'react';
import { api } from '../api';
import type { Order } from '../types';

const POLL_INTERVAL_MS = 1500;
const MAX_ATTEMPTS = 40; // ~1 dakika sonra vazgeç

interface PollingState {
  order: Order | null;
  error: string | null;
  timedOut: boolean;
}

/**
 * Siparişin durumu PENDING'den çıkana kadar backend'i periyodik sorgular.
 *
 * Neden polling? Sipariş asenkron işleniyor (Kafka saga). Alternatifler: WebSocket veya
 * Server-Sent Events ile backend'in sonucu push etmesi. Polling en basit olanı.
 */
export function useOrderPolling(orderId: string): PollingState {
  const [state, setState] = useState<PollingState>({ order: null, error: null, timedOut: false });

  useEffect(() => {
    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    let attempts = 0;

    const poll = async () => {
      attempts += 1;
      try {
        const order = await api.getOrder(orderId, controller.signal);
        setState({ order, error: null, timedOut: false });
        if (order.status !== 'PENDING') return; // nihai duruma ulaşıldı, dur
      } catch (e) {
        if (controller.signal.aborted) return; // bileşen unmount oldu, sessizce çık
        setState((s) => ({ ...s, error: (e as Error).message }));
      }
      if (attempts >= MAX_ATTEMPTS) {
        setState((s) => ({ ...s, timedOut: true }));
        return;
      }
      // setInterval yerine zincirleme setTimeout: bir istek yavaşsa istekler üst üste binmez.
      timer = setTimeout(poll, POLL_INTERVAL_MS);
    };

    void poll();

    // Cleanup: bileşen kaldırılınca bekleyen timer'ı ve uçuştaki isteği iptal et.
    return () => {
      controller.abort();
      clearTimeout(timer);
    };
  }, [orderId]);

  return state;
}
