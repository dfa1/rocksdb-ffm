package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

import static org.assertj.core.api.Assertions.assertThat;

/// An exception escaping an upcall terminates the JVM: [NativeLibrary#upcall(String, FunctionDescriptor)] logs it and
/// returns zero instead.
class UpcallSafetyNetTest {

    private static final Linker LINKER = Linker.nativeLinker();

    private static final MemorySegment VOID_STUB = NativeLibrary.upcall("failingVoid",
            FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));
    private static final MemorySegment LONG_STUB = NativeLibrary.upcall("failingLong",
            FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
    private static final MemorySegment BYTE_STUB = NativeLibrary.upcall("failingByte",
            FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.JAVA_LONG));
    private static final MemorySegment ADDRESS_STUB = NativeLibrary.upcall("failingAddress",
            FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));
    private static final MemorySegment DOUBLE_STUB = NativeLibrary.upcall("failingDouble",
            FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE));
    private static final MemorySegment WORKING_STUB = NativeLibrary.upcall("working",
            FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG));

    @SuppressWarnings("unused")
    private static void failingVoid(MemorySegment arg) {
        throw new IllegalStateException("boom");
    }

    @SuppressWarnings("unused")
    private static long failingLong(MemorySegment arg, int n) {
        throw new UnsupportedOperationException("boom");
    }

    @SuppressWarnings("unused")
    private static byte failingByte(long arg) {
        throw new AssertionError("boom");
    }

    @SuppressWarnings("unused")
    private static MemorySegment failingAddress(long arg) {
        throw new IllegalArgumentException("boom");
    }

    @SuppressWarnings("unused")
    private static double failingDouble() {
        throw new IllegalStateException("boom");
    }

    @SuppressWarnings("unused")
    private static long working(long arg) {
        return arg + 1;
    }

    private static MethodHandle call(MemorySegment stub, FunctionDescriptor fd) {
        return LINKER.downcallHandle(stub, fd);
    }

    @Test
    void voidUpcall_thatThrows_returnsToNativeCode() throws Throwable {
        // Given
        var handle = call(VOID_STUB, FunctionDescriptor.ofVoid(ValueLayout.ADDRESS));

        // When
        handle.invokeExact(MemorySegment.NULL);

        // Then -- reaching here at all: the JVM is alive
        assertThat(handle).isNotNull();
    }

    @Test
    void longUpcall_thatThrows_returnsZero() throws Throwable {
        // Given
        var handle = call(LONG_STUB, FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));

        // When
        long result = (long) handle.invokeExact(MemorySegment.NULL, 7);

        // Then
        assertThat(result).isZero();
    }

    @Test
    void byteUpcall_thatThrowsAnError_returnsZero() throws Throwable {
        // Given
        var handle = call(BYTE_STUB, FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.JAVA_LONG));

        // When
        byte result = (byte) handle.invokeExact(1L);

        // Then
        assertThat(result).isZero();
    }

    @Test
    void addressUpcall_thatThrows_returnsNull() throws Throwable {
        // Given
        var handle = call(ADDRESS_STUB, FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG));

        // When
        MemorySegment result = (MemorySegment) handle.invokeExact(1L);

        // Then
        assertThat(result.address()).isZero();
    }

    @Test
    void doubleUpcall_thatThrows_returnsZero() throws Throwable {
        // Given
        var handle = call(DOUBLE_STUB, FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE));

        // When
        double result = (double) handle.invokeExact();

        // Then
        assertThat(result).isZero();
    }

    @Test
    void upcall_thatDoesNotThrow_behavesAsBefore() throws Throwable {
        // Given
        var handle = call(WORKING_STUB, FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG));

        // When
        long result = (long) handle.invokeExact(41L);

        // Then
        assertThat(result).isEqualTo(42L);
    }
}
