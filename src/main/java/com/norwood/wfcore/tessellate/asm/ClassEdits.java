package com.norwood.wfcore.tessellate.asm;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

import java.util.ArrayList;
import java.util.List;

/**
 * Validate-then-mutate helpers for {@code postApply} edits: every lookup throws {@link IllegalStateException} on shape
 * mismatch, and nothing is mutated until every expected site has been found. Frames: Mixin writes COMPUTE_FRAMES.
 */
public final class ClassEdits {

    private ClassEdits() {
    }

    public static FieldNode field(ClassNode node, String name, String desc) {
        return node.fields.stream().filter(f -> f.name.equals(name) && f.desc.equals(desc)).findFirst()
                .orElseThrow(() -> new IllegalStateException(node.name + "." + name + desc + " missing"));
    }

    public static MethodNode method(ClassNode node, String name, String desc) {
        return node.methods.stream().filter(m -> m.name.equals(name) && m.desc.equals(desc)).findFirst()
                .orElseThrow(() -> new IllegalStateException(node.name + "." + name + desc + " missing"));
    }

    /**
     * {@code new from(); ... PUT field} => {@code new to()} in every method named {@code method} (any descriptor).
     * Exactly {@code expected} sites or throws. {@code to} must be assignable to the field type.
     */
    public static void swapNewFeedingField(ClassNode node, String method, String field, String from, String to, int expected) {
        List<AbstractInsnNode[]> sites = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method)) {
                continue;
            }
            for (AbstractInsnNode i : m.instructions) {
                if (i instanceof FieldInsnNode put && (put.getOpcode() == Opcodes.PUTFIELD || put.getOpcode() == Opcodes.PUTSTATIC)
                        && put.name.equals(field) && put.owner.equals(node.name)) {
                    sites.add(newSite(put, from));
                }
            }
        }
        if (sites.size() != expected) {
            throw new IllegalStateException(node.name + "." + method + ": expected " + expected + " `new " + from + "` feeding "
                    + field + ", found " + sites.size());
        }
        sites.forEach(s -> retarget(s, to));
    }

    private static AbstractInsnNode[] newSite(FieldInsnNode put, String from) {
        AbstractInsnNode init = realPrevious(put);
        if (!(init instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESPECIAL || !call.owner.equals(from)
                || !call.name.equals("<init>") || !call.desc.equals("()V")) {
            throw new IllegalStateException("field " + put.name + " is not fed by `new " + from + "()`");
        }
        return newSiteEndingAt(call, from);
    }

    private static AbstractInsnNode[] newSiteEndingAt(MethodInsnNode init, String from) {
        AbstractInsnNode dup = realPrevious(init);
        AbstractInsnNode neu = dup == null ? null : realPrevious(dup);
        if (dup == null || dup.getOpcode() != Opcodes.DUP || !(neu instanceof TypeInsnNode t) || t.getOpcode() != Opcodes.NEW
                || !t.desc.equals(from)) {
            throw new IllegalStateException("unexpected instantiation shape of " + from);
        }
        return new AbstractInsnNode[]{neu, init};
    }

    private static void retarget(AbstractInsnNode[] site, String to) {
        ((TypeInsnNode) site[0]).desc = to;
        ((MethodInsnNode) site[1]).owner = to;
    }

    private static AbstractInsnNode realPrevious(AbstractInsnNode i) {
        AbstractInsnNode p = i.getPrevious();
        while (p != null && p.getOpcode() < 0) {
            p = p.getPrevious();
        }
        return p;
    }
}
