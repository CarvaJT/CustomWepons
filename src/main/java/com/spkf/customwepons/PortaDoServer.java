package com.spkf.customwepons;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import net.kyori.adventure.key.Key;

import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/**
 * Entrega o resource pack pela própria porta do Minecraft, sem abrir mais nenhuma.
 * Usa um gancho interno do Paper (ChannelInitializeListenerHolder); se um dia desaparecer,
 * {@link #ligar} falha e o plugin continua com o servidor da porta de reserva.
 */
final class PortaDoServer {

    static final String CAMINHO = "/customwepons/";
    private static final Key CHAVE = Key.key(Pack.NAMESPACE, "pack_http");

    private PortaDoServer() {}

    static void ligar(Supplier<Pack> pack) {
        ChannelInitializeListenerHolder.addListener(CHAVE, canal -> instalar(canal, pack));
    }

    static void desligar() {
        ChannelInitializeListenerHolder.removeListener(CHAVE);
    }

    static void instalar(Channel canal, Supplier<Pack> pack) {
        canal.pipeline().addFirst("customwepons_pack", new Leitor(pack));
    }

    /** Fica à frente de tudo só até perceber se a ligação é um pedido HTTP ou um cliente de Minecraft. */
    private static final class Leitor extends ChannelInboundHandlerAdapter {

        private static final byte[] GET = "GET /".getBytes(StandardCharsets.US_ASCII);
        private static final int MAXIMO = 8192;

        private final Supplier<Pack> pack;
        private ByteBuf lido;
        private boolean respondido;

        Leitor(Supplier<Pack> pack) {
            this.pack = pack;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) {
            if (!(msg instanceof ByteBuf novo)) {
                ctx.fireChannelRead(msg);
                return;
            }
            if (respondido) {
                novo.release();
                return;
            }
            if (lido == null) lido = ctx.alloc().buffer();
            try {
                lido.writeBytes(novo);
            } finally {
                novo.release();
            }

            int n = Math.min(lido.readableBytes(), GET.length);
            for (int i = 0; i < n; i++) {
                if (lido.getByte(lido.readerIndex() + i) != GET[i]) {
                    // Minecraft: sai do caminho e devolve os bytes intactos.
                    ByteBuf tudo = lido;
                    lido = null;
                    ctx.pipeline().remove(this);
                    ctx.fireChannelRead(tudo);
                    return;
                }
            }
            String pedido = lido.toString(StandardCharsets.US_ASCII);
            if (pedido.contains("\r\n\r\n")) responder(ctx, pedido);
            else if (pedido.length() > MAXIMO) ctx.close();
        }

        private void responder(ChannelHandlerContext ctx, String pedido) {
            respondido = true;
            Pack atual = pack.get();
            boolean certo = atual != null && pedido.startsWith("GET " + CAMINHO + atual.hashHex() + ".zip ");
            byte[] corpo = certo ? atual.zip() : new byte[0];
            String cabecalho = "HTTP/1.1 " + (certo ? "200 OK" : "404 Not Found") + "\r\n"
                + "Content-Type: application/zip\r\nContent-Length: " + corpo.length + "\r\nConnection: close\r\n\r\n";
            ctx.writeAndFlush(Unpooled.wrappedBuffer(cabecalho.getBytes(StandardCharsets.US_ASCII), corpo))
                .addListener(ChannelFutureListener.CLOSE);
        }

        @Override
        public void handlerRemoved(ChannelHandlerContext ctx) {
            if (lido != null) lido.release();
            lido = null;
        }
    }
}
