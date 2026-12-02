package top.kzre.fxpopupmanager.util;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * 基于弱引用的哈希集合。内部桶节点统一擦除为 {@code Entry}（referent 为 Object），
 * 泛型只在公开 API 边界生效，避免 WeakReference 与哨兵键的类型冲突。
 *
 * <p>元素被 GC 回收后，其节点会在下一次 add / contains / remove / clear / cleanup / 迭代时摘除。
 * 不保证迭代顺序，允许单个 null 元素。
 *
 * <p><b>非线程安全。</b> 调用方必须在别处持有元素的强引用，否则集合会"自己变空"。
 *
 * @param <E> 元素类型
 */
public class WeakReferenceSet<E> {

    private static final int DEFAULT_CAPACITY = 16;
    private static final float LOAD_FACTOR = 0.75f;

    /** null 元素专用哨兵，装在 0 号桶，用于与"已被回收"区分。 */
    private static final Object NULL_KEY = new Object();

    private final ReferenceQueue<Object> garbage = new ReferenceQueue<>();

    private Entry[] buckets = new Entry[DEFAULT_CAPACITY];

    private int size = 0;
    private int modCount = 0;

    // ==================== 查询 ====================

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public boolean contains(Object obj) {
        cleanup();
        if (obj == null) return find(buckets[0], NULL_KEY) != null;
        return find(buckets[indexFor(hash(obj))], obj) != null;
    }

    // ==================== 修改 ====================

    public boolean add(E obj) {
        cleanup();
        if (obj == null) {
            if (find(buckets[0], NULL_KEY) != null) return false;
            buckets[0] = new Entry(NULL_KEY, 0, garbage, buckets[0]);
            bump();
            if (size > threshold()) resize();
            return true;
        }
        int h = hash(obj);
        int idx = indexFor(h);
        if (find(buckets[idx], obj) != null) return false;
        buckets[idx] = new Entry(obj, h, garbage, buckets[idx]);
        bump();
        if (size > threshold()) resize();
        return true;
    }

    public boolean remove(Object obj) {
        cleanup();
        if (obj == null) {
            Entry e = find(buckets[0], NULL_KEY);
            if (e == null) return false;
            unlink(0, e);
            bumpDown();
            return true;
        }
        int idx = indexFor(hash(obj));
        Entry e = find(buckets[idx], obj);
        if (e == null) return false;
        e.unlink();
        if (buckets[idx] == e) buckets[idx] = e.next;
        bumpDown();
        return true;
    }

    public void clear() {
        for (int i = 0; i < buckets.length; i++) {
            Entry e = buckets[i];
            while (e != null) {
                Entry next = e.next;
                e.clear();
                e.prev = e;
                e.next = e;
                e = next;
            }
            buckets[i] = null;
        }
        while (garbage.poll() != null) {
            // 排空队列；size 直接归零
        }
        size = 0;
        modCount++;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public void cleanup() {
        Reference<?> ref;
        while ((ref = garbage.poll()) != null) {
            Entry entry = (Entry) ref;
            int idx = indexFor(entry.hash);
            if (buckets[idx] == entry) buckets[idx] = entry.next;
            if (entry.prev != null || entry.next != null) {
                entry.unlink();
                size--;
                modCount++;
            }
        }
    }

    // ==================== 迭代 ====================

    public Iterator<E> iterator() {
        cleanup();
        return new Itr();
    }

    private class Itr implements Iterator<E> {

        private int expectedModCount = modCount;
        private int bucketIndex = 0;
        private Entry nextEntry;
        private Object nextElement;      // NULL_KEY 表示 null 元素
        private Entry lastReturned;

        Itr() {
            nextEntry = firstFrom(0);
        }

        @Override
        @SuppressWarnings("unchecked")
        public boolean hasNext() {
            check();
            if (nextElement != null) return true;
            while (nextEntry != null) {
                Object e = nextEntry.get();
                if (e != null) {
                    nextElement = e;
                    return true;
                }
                Entry stale = nextEntry;
                nextEntry = nextEntry.next;
                unlinkStale(stale);
                size--;
            }
            nextEntry = firstFrom(bucketIndex + 1);
            return false;
        }

        @Override
        @SuppressWarnings("unchecked")
        public E next() {
            if (!hasNext()) throw new NoSuchElementException();
            check();
            lastReturned = nextEntry;
            Object result = (nextElement == NULL_KEY) ? null : nextElement;
            nextEntry = nextEntry.next;
            nextElement = null;
            return (E) result;
        }

        @Override
        public void remove() {
            if (lastReturned == null) {
                throw new IllegalStateException(
                        "next() has not been called, or remove() already called");
            }
            check();
            if (lastReturned.keyIsNull) {
                unlink(0, lastReturned);
            } else {
                lastReturned.unlink();
                int idx = indexFor(lastReturned.hash);
                if (buckets[idx] == lastReturned) buckets[idx] = lastReturned.next;
            }
            size--;
            modCount++;
            expectedModCount = modCount;
            lastReturned = null;
        }

        private Entry firstFrom(int from) {
            for (int i = Math.max(0, from); i < buckets.length; i++) {
                if (buckets[i] != null) {
                    bucketIndex = i;
                    return buckets[i];
                }
            }
            bucketIndex = buckets.length;
            return null;
        }

        private void check() {
            if (expectedModCount != modCount) throw new ConcurrentModificationException();
        }
    }

    // ==================== 内部 ====================

    private void unlinkStale(Entry stale) {
        if (stale.keyIsNull) {
            unlink(0, stale);
            return;
        }
        int idx = indexFor(stale.hash);
        if (buckets[idx] == stale) buckets[idx] = stale.next;
        stale.unlink();
    }

    private void unlink(int idx, Entry e) {
        if (buckets[idx] == e) buckets[idx] = e.next;
        e.unlink();
    }

    private Entry find(Entry head, Object target) {
        Entry e = head;
        while (e != null) {
            Object cur = e.keyIsNull ? NULL_KEY : e.get();
            if (cur != null && cur == target) return e;
            e = e.next;
        }
        return null;
    }

    private void bump()      { size++; modCount++; }
    private void bumpDown()  { size--; modCount++; }

    private int threshold() {
        return (int) (buckets.length * LOAD_FACTOR);
    }

    @SuppressWarnings("unchecked")
    private void resize() {
        Entry[] old = buckets;
        Entry[] next = new Entry[old.length << 1];
        if (old[0] != null) next[0] = old[0];          // null 桶整体搬运
        for (int i = 1; i < old.length; i++) {
            Entry e = old[i];
            while (e != null) {
                Entry n = e.next;
                if (!e.keyIsNull && e.get() == null) {
                    e.unlink();
                    size--;                             // 死节点不迁移
                } else {
                    int idx = indexFor(e.hash);
                    e.next = next[idx];
                    e.prev = null;
                    if (next[idx] != null) next[idx].prev = e;
                    next[idx] = e;
                }
                e = n;
            }
        }
        buckets = next;
    }

    private static int hash(Object o) {
        int h = System.identityHashCode(o);
        return h ^ (h >>> 16);
    }

    private int indexFor(int hash) {
        return hash & (buckets.length - 1);
    }

    // ==================== 桶节点（内部擦除） ====================

    private static final class Entry extends WeakReference<Object> {

        final boolean keyIsNull;
        final int hash;
        Entry prev, next;

        /** 普通元素节点。 */
        Entry(Object referent, int hash, ReferenceQueue<Object> queue, Entry next) {
            super(referent, queue);
            this.keyIsNull = false;
            this.hash = hash;
            this.next = next;
            if (next != null) next.prev = this;
        }

        /** null 元素节点：referent 传哨兵本身，靠 keyIsNull 与"已回收"区分。 */
        Entry(Object nullMarker, ReferenceQueue<Object> queue, Entry next) {
            super(nullMarker, queue);
            this.keyIsNull = true;
            this.hash = 0;
            this.next = next;
            if (next != null) next.prev = this;
        }

        void unlink() {
            if (prev != null) prev.next = next;
            if (next != null) next.prev = prev;
            prev = this;
            next = this;
        }
    }
}