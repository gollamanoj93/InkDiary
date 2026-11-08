import { Injectable } from '@angular/core';

type StoreName = 'kv' | 'files';

const DB_NAME = 'inkday-device';
const DB_VERSION = 1;

/**
 * A small key-value wrapper over IndexedDB for the diary kept on this device. IndexedDB holds
 * blobs (scanned files) and far more data than localStorage. If the browser blocks it (some
 * private windows do), data is kept in memory for the session instead.
 */
@Injectable({ providedIn: 'root' })
export class GuestDatabase {
  private readonly db: Promise<IDBDatabase | null> = this.open();
  private readonly memory = new Map<string, unknown>();

  /** False when the browser refuses IndexedDB, so nothing survives a reload. */
  readonly persistent: Promise<boolean> = this.db.then((db) => db !== null);

  async get<T>(store: StoreName, key: string): Promise<T | undefined> {
    const db = await this.db;
    if (!db) return this.memory.get(`${store}:${key}`) as T | undefined;
    return new Promise((resolve, reject) => {
      const request = db.transaction(store, 'readonly').objectStore(store).get(key);
      request.onsuccess = () => resolve(request.result as T | undefined);
      request.onerror = () => reject(request.error);
    });
  }

  async put(store: StoreName, key: string, value: unknown): Promise<void> {
    const db = await this.db;
    if (!db) {
      this.memory.set(`${store}:${key}`, value);
      return;
    }
    await this.write(db, store, (s) => s.put(value, key));
  }

  async delete(store: StoreName, key: string): Promise<void> {
    const db = await this.db;
    if (!db) {
      this.memory.delete(`${store}:${key}`);
      return;
    }
    await this.write(db, store, (s) => s.delete(key));
  }

  async clear(store: StoreName): Promise<void> {
    const db = await this.db;
    if (!db) {
      [...this.memory.keys()].filter((k) => k.startsWith(`${store}:`)).forEach((k) => this.memory.delete(k));
      return;
    }
    await this.write(db, store, (s) => s.clear());
  }

  /** Resolves once the transaction is committed, so a write isn't lost if the tab closes right after. */
  private write(db: IDBDatabase, store: StoreName, action: (s: IDBObjectStore) => IDBRequest): Promise<void> {
    return new Promise((resolve, reject) => {
      const tx = db.transaction(store, 'readwrite');
      action(tx.objectStore(store));
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
      tx.onabort = () => reject(tx.error ?? new Error('The browser couldn’t save to this device. It may be out of space.'));
    });
  }

  private open(): Promise<IDBDatabase | null> {
    return new Promise((resolve) => {
      try {
        const request = indexedDB.open(DB_NAME, DB_VERSION);
        request.onupgradeneeded = () => {
          const db = request.result;
          if (!db.objectStoreNames.contains('kv')) db.createObjectStore('kv');
          if (!db.objectStoreNames.contains('files')) db.createObjectStore('files');
        };
        request.onsuccess = () => resolve(request.result);
        request.onerror = () => resolve(null);
        request.onblocked = () => resolve(null);
      } catch {
        resolve(null);
      }
    });
  }
}
