package io.netty.buffer;

import java.nio.ByteBuffer;

/**
 * Copyright (c) 2022 lax1dude. All Rights Reserved.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 * 
 */
public class Unpooled {

        public static final ByteBuf EMPTY_BUFFER = ByteBuf.allocate(0, 0);

        public static ByteBuf buffer() {
                return ByteBuf.allocate(256, Integer.MAX_VALUE);
        }

        public static ByteBuf buffer(int length) {
                return ByteBuf.allocate(length, Integer.MAX_VALUE);
        }

        public static ByteBuf buffer(int length, int maxLength) {
                return ByteBuf.allocate(length, maxLength);
        }

        public static ByteBuf buffer(ByteBuffer data, int maxLength) {
                return ByteBuf.allocate(data, maxLength);
        }

        public static ByteBuf buffer(byte[] data, int maxLength) {
                return ByteBuf.allocate(ByteBuffer.wrap(data), maxLength);
        }

        public static ByteBuf wrappedBuffer(ByteBuf buf) {
                ByteBuf ret = buf.duplicate();
                // the clone's duplicate() resets the indices (unlike upstream netty,
                // which shares them) - restore them so a wrapped buffer is READABLE
                ret.setIndex(buf.readerIndex(), buf.writerIndex());
                return ret;
        }

        public static ByteBuf wrappedBuffer(byte[] array) {
                int size = array.length;
                if (size == 0) {
                        return EMPTY_BUFFER;
                }
                ByteBuf ret = buffer(array, size).duplicate();
                // the wrapped content already exists: a real netty wrappedBuffer
                // starts with readerIndex 0 / writerIndex length, but this clone's
                // AbstractByteBuf defaults both indices to 0 - which made every
                // "writeBytes(wrappedBuffer)" transfer readableBytes() = 0 bytes and
                // silently emptied every packet payload built from a byte array
                // (TuffX plugin channels, below-zero chunk streaming, the anchor
                // overlay). Index the duplicate properly.
                ret.setIndex(0, size);
                return ret;
        }
}