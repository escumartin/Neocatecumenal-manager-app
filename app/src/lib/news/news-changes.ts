type Listener = () => void;

const listeners = new Set<Listener>();

export function subscribeNewsChanges(listener: Listener): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

export function notifyNewsChanged() {
  listeners.forEach((listener) => listener());
}
