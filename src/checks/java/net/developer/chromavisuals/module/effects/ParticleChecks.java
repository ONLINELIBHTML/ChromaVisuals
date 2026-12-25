package net.developer.chromavisuals.module.effects;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.CodeModel;
import java.lang.classfile.instruction.InvokeInstruction;
import java.util.List;

/** Проверяем реальный путь создания частиц в клиенте без запуска графики. */
public final class ParticleChecks {
    private static final String ENGINE = "net/minecraft/client/particle/ParticleEngine";
    private static final String MIXIN = "net/developer/chromavisuals/client/mixin/ParticleLimitMixin";

    private static List<String> calls(String owner, String name) throws IOException {
        try (var stream = ParticleChecks.class.getResourceAsStream("/" + owner + ".class")) {
            if (stream == null) throw new AssertionError(owner);
            return ClassFile.of().parse(stream.readAllBytes()).methods().stream()
                    .filter(method -> method.methodName().equalsString(name))
                    .flatMap(method -> method.code().stream())
                    .flatMap(CodeModel::elementStream)
                    .filter(InvokeInstruction.class::isInstance)
                    .map(InvokeInstruction.class::cast)
                    .map(call -> call.owner().asInternalName() + "." + call.name().stringValue() + call.type().stringValue())
                    .toList();
        }
    }

    public static void main(String[] args) throws IOException {
        var factory = calls(ENGINE, "createParticle");
        assert factory.contains(ENGINE + ".add(Lnet/minecraft/client/particle/Particle;)V") : factory;
        var starter = calls("net/minecraft/client/particle/FireworkParticles$Starter", "createParticle");
        assert starter.stream().anyMatch(s -> s.startsWith(ENGINE + ".createParticle(")) : starter;
        assert starter.stream().anyMatch(s -> s.endsWith(".setTrail(Z)V")) : starter;
        var filter = calls(MIXIN, "chromavisuals$enqueue");
        assert filter.stream().anyMatch(s -> s.endsWith(".cullParticle(DDD)Z")) : filter;
        assert filter.stream().noneMatch(s -> s.contains(".setReturnValue(")) : filter;
        // This suite already has Minecraft on its runtime classpath.
        net.developer.chromavisuals.client.render.RenderCoreChecks.main(args);
    }
}
