/* Original ARM7TDMI diagnostic, no Nintendo logo, BIOS or commercial content.
   Paints the GBA mode 3 framebuffer blue or green when A is pressed. */
.syntax unified
.cpu arm7tdmi
.arm
.section .text,"ax"
.global _start
_start:
    ldr r4, =0x04000000
    ldr r5, =0x04000130
    ldr r6, =0x0403
    strh r6, [r4]
    ldr r7, =0x06000000
    ldr r8, =38400
    ldr r9, =0x7c00
    ldr r10, =0x03e0
loop:
    ldrh r1, [r5]
    tst r1, #1
    moveq r2, r10
    movne r2, r9
    mov r0, r7
    mov r3, r8
paint:
    strh r2, [r0], #2
    subs r3, r3, #1
    bne paint
    b loop
.ltorg
.balign 4
.ascii "SRAM_V110"
.balign 4
