package com.jaypetez.byrdman.ui

/**
 * A set kept in ascending order (#29): the common-Kotlin stand-in for `java.util.TreeSet` and
 * `sortedSetOf`, which are JVM-only. It iterates and prints (`[a, b]`) exactly as the TreeSet did,
 * which matters because the save encoders join these sets into the save text ([Progress.encode]).
 * Elements are compared with [compareTo], as a TreeSet with no comparator compares them, so two
 * elements that compare equal are one element. A sorted list underneath: the sets are small (a
 * few dozen ids at most), so a binary search and an insert beat a tree.
 */
class SortedSet<T : Comparable<T>>() : AbstractMutableSet<T>() {
    private val items = ArrayList<T>()

    constructor(elements: Iterable<T>) : this() {
        addAll(elements)
    }

    override val size: Int get() = items.size

    override fun contains(element: T): Boolean = items.binarySearch(element) >= 0

    override fun add(element: T): Boolean {
        val i = items.binarySearch(element)
        if (i >= 0) return false
        items.add(-i - 1, element)
        return true
    }

    override fun remove(element: T): Boolean {
        val i = items.binarySearch(element)
        if (i < 0) return false
        items.removeAt(i)
        return true
    }

    override fun clear() = items.clear()

    /** The smallest element (TreeSet's `first()`); throws when empty. */
    fun first(): T = items.first()

    /** Removes and returns the smallest element, or null when empty (TreeSet's `pollFirst()`). */
    fun pollFirst(): T? = if (items.isEmpty()) null else items.removeAt(0)

    override fun iterator(): MutableIterator<T> = object : MutableIterator<T> {
        private var next = 0
        private var last = -1
        override fun hasNext() = next < items.size
        override fun next(): T {
            if (next >= items.size) throw NoSuchElementException()
            last = next
            return items[next++]
        }
        override fun remove() {
            check(last >= 0) { "next() first" }
            items.removeAt(last)
            next = last
            last = -1
        }
    }
}

/**
 * A map kept in ascending key order (#29): the common-Kotlin stand-in for `java.util.TreeMap`,
 * `sortedMapOf` and `toSortedMap()`, which are JVM-only. It iterates and prints (`{k=v, …}`)
 * exactly as the TreeMap did, which matters because the save encoders write its entries in order.
 * Keys are compared with [compareTo], as a TreeMap with no comparator compares them. Sorted lists
 * underneath: the maps are small (a few dozen entries at most).
 */
class SortedMap<K : Comparable<K>, V>() : AbstractMutableMap<K, V>() {
    private val keyList = ArrayList<K>()
    private val valueList = ArrayList<V>()

    constructor(from: Map<out K, V>) : this() {
        putAll(from)
    }

    override val size: Int get() = keyList.size

    override fun containsKey(key: K): Boolean = keyList.binarySearch(key) >= 0

    override fun get(key: K): V? {
        val i = keyList.binarySearch(key)
        return if (i >= 0) valueList[i] else null
    }

    override fun put(key: K, value: V): V? {
        val i = keyList.binarySearch(key)
        if (i >= 0) return valueList.set(i, value)
        keyList.add(-i - 1, key)
        valueList.add(-i - 1, value)
        return null
    }

    override fun remove(key: K): V? {
        val i = keyList.binarySearch(key)
        if (i < 0) return null
        keyList.removeAt(i)
        return valueList.removeAt(i)
    }

    override fun clear() {
        keyList.clear()
        valueList.clear()
    }

    /** The smallest key (TreeMap's `firstKey()`); throws when empty. */
    fun firstKey(): K = keyList.first()

    /** The largest key (TreeMap's `lastKey()`); throws when empty. */
    fun lastKey(): K = keyList.last()

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> = object : AbstractMutableSet<MutableMap.MutableEntry<K, V>>() {
        override val size: Int get() = keyList.size

        override fun add(element: MutableMap.MutableEntry<K, V>): Boolean = throw UnsupportedOperationException("put instead")

        override fun iterator(): MutableIterator<MutableMap.MutableEntry<K, V>> = object : MutableIterator<MutableMap.MutableEntry<K, V>> {
            private var next = 0
            private var last = -1
            override fun hasNext() = next < keyList.size
            override fun next(): MutableMap.MutableEntry<K, V> {
                if (next >= keyList.size) throw NoSuchElementException()
                last = next
                return Entry(keyList[next++])
            }
            override fun remove() {
                check(last >= 0) { "next() first" }
                keyList.removeAt(last)
                valueList.removeAt(last)
                next = last
                last = -1
            }
        }
    }

    /** One entry, live like a TreeMap's: [setValue] writes through to the map. Prints `k=v`. */
    private inner class Entry(override val key: K) : MutableMap.MutableEntry<K, V> {
        @Suppress("UNCHECKED_CAST")
        override val value: V get() = get(key) as V
        @Suppress("UNCHECKED_CAST")
        override fun setValue(newValue: V): V = put(key, newValue) as V
        override fun equals(other: Any?) = other is Map.Entry<*, *> && other.key == key && other.value == value
        override fun hashCode() = key.hashCode() xor value.hashCode()
        override fun toString() = "$key=$value"
    }
}

/** This map's entries in ascending key order, as a [SortedMap] (`toSortedMap()` is JVM-only). */
fun <K : Comparable<K>, V> Map<out K, V>.toSorted(): SortedMap<K, V> = SortedMap(this)
