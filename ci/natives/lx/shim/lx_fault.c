// lx shim: crash and exit reports for translated code. MobiVM owns SIGSEGV/SIGBUS (its null-pointer checks), so this
// handler sits in front of it and passes every fault on, except one whose program counter is inside a translated
// library: that one is written to the log as library + offset, with the return addresses found by following the frame
// pointers, before the default action makes the usual crash report. An exit() from the app is logged too, so a game
// that quits on purpose is told apart from one that dies.
#ifndef _GNU_SOURCE
#define _GNU_SOURCE   /* Dl_info on Linux, for the syntax check; Darwin has it anyway */
#endif
#include "lx_shim.h"
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <unistd.h>
#include <dlfcn.h>
#include <pthread.h>
#ifdef __APPLE__
#include <mach/mach.h>
#endif

struct lx_lib { const char *name; long ninits; void (**inits)(int, char **, char **); long nexps; void *exps; char *text; char *data; };
extern struct { long n; struct lx_lib *lib[]; } __lx_libs __asm__("___lx_libs");

static const char *base(const char *p) { const char *b = strrchr(p, '/'); return b ? b + 1 : p; }
// all translated libraries sit in one binary, so one library's text..data range can take in the next library's text:
// the library is the one whose text starts closest below the address
static struct lx_lib *lib_at(uintptr_t a) {
  struct lx_lib *best = NULL;
  for (long i = 0; i < __lx_libs.n; i++) { struct lx_lib *L = __lx_libs.lib[i];
    if (a >= (uintptr_t)L->text && a < (uintptr_t)L->data && (!best || L->text > best->text)) best = L; }
  return best;
}
static void say(const char *s) { write(2, s, strlen(s)); }
static void where(const char *what, uintptr_t a) {
  char b[256]; struct lx_lib *L = lib_at(a);
  if (L) snprintf(b, sizeof b, "lx:   %s %s+0x%lx\n", what, base(L->name), (unsigned long)(a - (uintptr_t)L->text));
  else {   // name the iOS-side function (a shim, the runtime or a system library): dladdr isn't signal-safe, but this
           // handler only runs on the way to a crash
    Dl_info d; memset(&d, 0, sizeof d);
    if (dladdr((void *)a, &d) && d.dli_fname)
      snprintf(b, sizeof b, "lx:   %s 0x%lx (not translated code: %s+0x%lx in %s)\n", what, (unsigned long)a,
               d.dli_sname ? d.dli_sname : "?", (unsigned long)(a - (uintptr_t)(d.dli_saddr ? d.dli_saddr : d.dli_fbase)), base(d.dli_fname));
    else snprintf(b, sizeof b, "lx:   %s 0x%lx (not translated code)\n", what, (unsigned long)a);
  }
  say(b);
}

// a thread's calls, read from the frame-pointer chain (translated Android code and Apple's keep one): for a wait that
// never ends, which a thread sample can't name because the translated code has no symbols (Unity, Dec 22)
void lx_backtrace(const char *why) {
  char b[160]; snprintf(b, sizeof b, "lx: %s; thread %p calls:\n", why, (void *)pthread_self()); say(b);
  uintptr_t lo = (uintptr_t)pthread_get_stackaddr_np(pthread_self()) - pthread_get_stacksize_np(pthread_self());
  uintptr_t hi = (uintptr_t)pthread_get_stackaddr_np(pthread_self());
  uintptr_t fp = (uintptr_t)__builtin_frame_address(0);
  for (int i = 0; i < 24 && fp >= lo && fp + 16 <= hi && !(fp & 7); i++) {
    uintptr_t next = ((uintptr_t *)fp)[0], lr = ((uintptr_t *)fp)[1] & 0x0000000fffffffffULL;
    if (lr) where("at", lr);
    if (next <= fp) break;
    fp = next;
  }
  // code built without frame pointers breaks that chain: also name the return addresses into translated code that sit
  // on the stack (a word whose instruction before it is a call), nearest first
  uintptr_t sp = (uintptr_t)__builtin_frame_address(0); int shown = 0;
  for (uintptr_t p = sp; p + 8 <= hi && p < sp + 16384 && shown < 24; p += 8) {
    uintptr_t v = *(uintptr_t *)p & 0x0000000fffffffffULL;
    if ((v & 3) || !lib_at(v)) continue;
    uint32_t insn = *(uint32_t *)(v - 4);
    if ((insn & 0xFC000000u) == 0x94000000u || (insn & 0xFFFFFC1Fu) == 0xD63F0000u) { where("stack", v); shown++; }
  }
}

// the registers at a fault in translated code, each named as library text or data + offset where it points there, with
// the two words it points at when they can be read: a pointer whose object reads as zeros tells a missed relocation
// or an overwrite apart from a pointer gone wrong (Kakuro's Flutter drawing found an object with no vtable, Dec 29)
static int peek(uintptr_t a, uint64_t out[2]) {
#ifdef __APPLE__
  vm_size_t got = 0;
  return a && !(a & 7) && vm_read_overwrite(mach_task_self(), (vm_address_t)a, 16, (vm_address_t)out, &got) == KERN_SUCCESS && got == 16;
#else
  (void)a; (void)out; return 0;
#endif
}
__attribute__((unused)) static void regs(const unsigned long long *x, uintptr_t sp) {
  for (int i = 0; i < 31; i++) {
    uintptr_t v = (uintptr_t)x[i]; char b[256], w[96] = ""; uint64_t m[2];
    if (peek(v, m)) snprintf(w, sizeof w, " -> [%llx %llx]", (unsigned long long)m[0], (unsigned long long)m[1]);
    struct lx_lib *L = NULL, *D = NULL;
    for (long k = 0; k < __lx_libs.n; k++) { struct lx_lib *M = __lx_libs.lib[k];
      if (v >= (uintptr_t)M->data && v - (uintptr_t)M->data < (16u << 20) && (!D || M->data > D->data)) D = M; }
    L = lib_at(v);
    if (L && (!D || L->text > D->data)) snprintf(b, sizeof b, "lx:   x%d %lx = %s text+0x%lx%s\n", i, (unsigned long)v, base(L->name), (unsigned long)(v - (uintptr_t)L->text), w);
    else if (D) snprintf(b, sizeof b, "lx:   x%d %lx = %s data+0x%lx%s\n", i, (unsigned long)v, base(D->name), (unsigned long)(v - (uintptr_t)D->data), w);
    else snprintf(b, sizeof b, "lx:   x%d %lx%s\n", i, (unsigned long)v, w);
    say(b);
  }
  char b[96]; snprintf(b, sizeof b, "lx:   sp %lx\n", (unsigned long)sp); say(b);
  int shown = 0;   // return addresses into translated code on the stack (code without frame pointers breaks the chain)
  for (uintptr_t p = sp; p < sp + 4096 && shown < 16; p += 8) { uint64_t m[2];
    if (!peek(p, m)) break;
    uintptr_t v = (uintptr_t)m[0] & 0x0000000fffffffffULL;
    if ((v & 3) || !lib_at(v)) continue;
    uint32_t insn = *(uint32_t *)(v - 4);
    if ((insn & 0xFC000000u) == 0x94000000u || (insn & 0xFFFFFC1Fu) == 0xD63F0000u) { where("stack", v); shown++; }
  }
}

static struct sigaction prev[32];
static const int sigs[] = { SIGSEGV, SIGBUS, SIGILL, SIGFPE, SIGTRAP, SIGABRT };

// a 32-bit app's code (ci/natives/a32) runs outside the translated libraries above, so its faults went on to MobiVM
// unnamed and the app was just gone (Flappy Bird's SIGBUS in the Simulator, Dec 25): the a32 runtime names the place
// (weak definitions that ci/natives/a32's strong ones replace in a 32-bit app; a weak reference fails a Mach-O link)
__attribute__((weak)) int a32_describe_thread(const void *pc, const unsigned long long *regs, char *out, size_t n) { (void)pc; (void)regs; (void)out; (void)n; return 0; }
__attribute__((weak)) uint8_t *a32_window_base(void) { return NULL; }
static void fault(int sig, siginfo_t *si, void *ucv) {
  if (sig == SIGABRT) say("lx: abort() was called\n");
#if defined(__arm64__) || defined(__aarch64__)
  ucontext_t *uc = (ucontext_t *)ucv;
#ifdef __darwin_arm_thread_state64_get_pc
  uintptr_t pc = (uintptr_t)__darwin_arm_thread_state64_get_pc(uc->uc_mcontext->__ss), lr = (uintptr_t)__darwin_arm_thread_state64_get_lr(uc->uc_mcontext->__ss),
            fp = (uintptr_t)__darwin_arm_thread_state64_get_fp(uc->uc_mcontext->__ss), sp = (uintptr_t)__darwin_arm_thread_state64_get_sp(uc->uc_mcontext->__ss);
#else
  uintptr_t pc = (uintptr_t)uc->uc_mcontext->__ss.__pc, lr = (uintptr_t)uc->uc_mcontext->__ss.__lr, fp = (uintptr_t)uc->uc_mcontext->__ss.__fp, sp = (uintptr_t)uc->uc_mcontext->__ss.__sp;
#endif
  if (sig != SIGABRT) {
    static int told32;
    char d[1100]; int w = told32 < 4 ? a32_describe_thread((const void *)pc, (const unsigned long long *)uc->uc_mcontext->__ss.__x, d, sizeof d) : 0;
    if (w) {
      told32++;
      uintptr_t fa = (uintptr_t)(si ? si->si_addr : 0), wb = (uintptr_t)a32_window_base();
      char b[1300];
      if (wb && fa >= wb && fa - wb < (1ull << 32))
        snprintf(b, sizeof b, "lx: signal %d in a 32-bit app, guest address %#lx; %s\n", sig, (unsigned long)(fa - wb), d);
      else snprintf(b, sizeof b, "lx: signal %d in a 32-bit app, host address %p (guest window at %p); %s\n", sig, (void *)fa, (void *)wb, d);
      say(b); where("host pc", pc); where("host lr", lr);
    }
  }
  if (lib_at(pc)) {
    char b[160]; snprintf(b, sizeof b, "lx: signal %d in translated code, address %p\n", sig, si ? si->si_addr : NULL); say(b);
    where("at", pc); where("called from", lr);
    for (int i = 0; i < 24 && fp && !(fp & 7); i++) {
      uintptr_t next = ((uintptr_t *)fp)[0], ret = ((uintptr_t *)fp)[1];
      if (ret) where("from", ret);
      if (next <= fp) break; fp = next;
    }
    regs((const unsigned long long *)uc->uc_mcontext->__ss.__x, sp);
    sigaction(sig, &(struct sigaction){ .sa_handler = SIG_DFL }, NULL);   // returning re-runs the faulting instruction
    return;
  }
  // not in translated code, but called from it (a shim, libc, GL, or Java reached through JNI): say so, then pass it on
  // as usual (MobiVM may turn it into a Java exception). Only the first few, so a game's caught exceptions don't flood.
  static int told;
  if (told < 4) {
    uintptr_t f = fp, hit = 0;
    for (int i = 0; i < 32 && f && !(f & 7); i++) {
      uintptr_t next = ((uintptr_t *)f)[0], ret = ((uintptr_t *)f)[1];
      if (lib_at(ret)) { hit = ret; break; }
      if (next <= f) break; f = next;
    }
    if (hit || lib_at(lr)) {
      told++;
      char b[200]; snprintf(b, sizeof b, "lx: signal %d outside translated code, address %p, with translated code below it on the stack\n", sig, si ? si->si_addr : NULL); say(b);
      where("at", pc); where("called from", lr);
#ifdef __APPLE__
      {   // what the faulting address is now (unmapped, or mapped without the access), and the first registers: an object
          // the VM still uses whose memory went away reads differently from a pointer gone wrong (React Native, Dec 28)
        const unsigned long long *x = (const unsigned long long *)uc->uc_mcontext->__ss.__x; char r[400];
        vm_address_t at = (vm_address_t)(si ? si->si_addr : 0); vm_size_t size = 0; vm_region_basic_info_data_64_t info; mach_msg_type_number_t c = VM_REGION_BASIC_INFO_COUNT_64; mach_port_t obj = MACH_PORT_NULL;
        uintptr_t want = (uintptr_t)at;
        if (vm_region_64(mach_task_self(), &at, &size, VM_REGION_BASIC_INFO_64, (vm_region_info_t)&info, &c, &obj) == KERN_SUCCESS)
          snprintf(r, sizeof r, "lx:   the address %s: region %p-%p, protection %d (max %d)\n", at > want ? "is unmapped; next" : "is mapped", (void *)at, (void *)(at + size), info.protection, info.max_protection);
        else snprintf(r, sizeof r, "lx:   the address is unmapped (no region after it)\n");
        say(r);
        snprintf(r, sizeof r, "lx:   x0 %llx x1 %llx x2 %llx x3 %llx x8 %llx x9 %llx x19 %llx x20 %llx x21 %llx\n", x[0], x[1], x[2], x[3], x[8], x[9], x[19], x[20], x[21]); say(r);
      }
#endif
      for (int i = 0; i < 24 && fp && !(fp & 7); i++) {
        uintptr_t next = ((uintptr_t *)fp)[0], ret = ((uintptr_t *)fp)[1];
        if (ret) where("from", ret);
        if (next <= fp) break; fp = next;
      }
    }
  }
#endif
  struct sigaction *p = &prev[sig];
  if (p->sa_flags & SA_SIGINFO) { if (p->sa_sigaction) { p->sa_sigaction(sig, si, ucv); return; } }
  else if (p->sa_handler == SIG_IGN) return;
  else if (p->sa_handler != SIG_DFL && p->sa_handler) { p->sa_handler(sig); return; }
  sigaction(sig, &(struct sigaction){ .sa_handler = SIG_DFL }, NULL);
}

static void at_exit(void) { say("lx: the app is exiting (exit() was called)\n"); }

void lx_fault_install(void) {
  static int done; if (done) return; done = 1;
  atexit(at_exit);
  for (size_t i = 0; i < sizeof sigs / sizeof *sigs; i++) {
    struct sigaction a; memset(&a, 0, sizeof a);
    sigaction(sigs[i], NULL, &prev[sigs[i]]);
    a.sa_sigaction = fault; a.sa_flags = SA_SIGINFO | SA_ONSTACK | (prev[sigs[i]].sa_flags & SA_NODEFER);
    a.sa_mask = prev[sigs[i]].sa_mask;
    sigaction(sigs[i], &a, NULL);
  }
}
