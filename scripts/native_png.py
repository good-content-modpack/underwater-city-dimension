"""Validate an entire native RGB or RGBA framebuffer with bounded decompression."""
import struct
import zlib


MAX_PNG_BYTES = 80 * 1024 * 1024


def png_dimensions(path):
    with path.open('rb') as stream:
        data = stream.read(MAX_PNG_BYTES + 1)
    if len(data) > MAX_PNG_BYTES or data[:8] != b'\x89PNG\r\n\x1a\n':
        raise ValueError('Invalid or oversized native PNG: ' + str(path))
    offset = 8
    dimensions = None
    channels = None
    compressed = []
    idat_closed = ended = palette = False
    while offset < len(data):
        if offset + 12 > len(data):
            raise ValueError('Truncated PNG chunk')
        size, = struct.unpack_from('>I', data, offset)
        kind = data[offset + 4:offset + 8]
        if any(not (65 <= value <= 90 or 97 <= value <= 122) for value in kind):
            raise ValueError('Invalid PNG chunk type')
        if offset == 8 and kind != b'IHDR':
            raise ValueError('IHDR must be the first PNG chunk')
        if offset + size + 12 > len(data):
            raise ValueError('Truncated PNG body')
        body = data[offset + 8:offset + 8 + size]
        crc, = struct.unpack_from('>I', data, offset + 8 + size)
        if zlib.crc32(kind + body) != crc:
            raise ValueError('PNG checksum mismatch')
        if kind == b'IHDR':
            if dimensions is not None or size != 13:
                raise ValueError('Ambiguous PNG dimensions')
            dimensions = struct.unpack('>II', body[:8])
            if body[8] != 8 or body[9] not in (2, 6) or body[10:] != b'\0\0\0':
                raise ValueError('Unexpected native RGB/RGBA PNG format')
            channels = 4 if body[9] == 6 else 3
            if not 0 < dimensions[0] <= 4096 or not 0 < dimensions[1] <= 4096:
                raise ValueError('Unbounded PNG dimensions')
        elif kind == b'PLTE':
            if palette or compressed or not 0 < size <= 768 or size % 3:
                raise ValueError('Invalid native RGB/RGBA PNG palette')
            palette = True
        elif kind == b'IDAT':
            if idat_closed:
                raise ValueError('PNG IDAT chunks must be consecutive')
            compressed.append(body)
        else:
            if 65 <= kind[0] <= 90 and kind != b'IEND':
                raise ValueError('Unsupported critical PNG chunk')
            if compressed:
                idat_closed = True
        offset += size + 12
        if kind == b'IEND':
            if size:
                raise ValueError('Nonempty PNG IEND')
            ended = True
            break
    if not ended or offset != len(data) or dimensions is None or not compressed:
        raise ValueError('Incomplete/trailing PNG data')
    stride = dimensions[0] * channels + 1
    wanted = stride * dimensions[1]
    decoder = zlib.decompressobj()
    try:
        pixels = decoder.decompress(b''.join(compressed), wanted + 1)
    except zlib.error as error:
        raise ValueError('Invalid PNG pixel compression') from error
    if (len(pixels) != wanted or not decoder.eof or decoder.unconsumed_tail or decoder.unused_data
            or any(pixels[row * stride] > 4 for row in range(dimensions[1]))):
        raise ValueError('Invalid/truncated native PNG pixels')
    return dimensions
