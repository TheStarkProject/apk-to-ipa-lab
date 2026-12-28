using System.Reflection;
using System.Runtime.InteropServices;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace Apk2Ipa;

/// <summary>What went wrong, in plain words, and what to do about it: the rules are ci/local/problems.json, built into
/// the exe, so this app, the Linux app and ci/local/explain.py all say the same thing for the same log.</summary>
public static class Problems
{
    public sealed record Problem(string Title, string Fix, string Id);
    const int Tail = 400;
    static JsonNode rules;

    static JsonNode Rules()
    {
        if (rules != null) return rules;
        try
        {
            using var s = Assembly.GetExecutingAssembly().GetManifestResourceStream("problems.json");
            using var r = new StreamReader(s);
            rules = JsonNode.Parse(r.ReadToEnd());
        }
        catch { rules = new JsonObject { ["rules"] = new JsonArray(), ["fallback"] = new JsonObject() }; }
        return rules;
    }

    /// <summary>kind: convert, setup or online.</summary>
    public static Problem Explain(string text, string kind)
    {
        var lines = (text ?? "").Replace("\r", "").Split('\n');
        if (lines.Length > Tail) lines = lines[^Tail..];
        foreach (var rule in Rules()["rules"]?.AsArray() ?? new JsonArray())
        {
            string only = rule["only"]?.GetValue<string>();
            if (only != null && only != kind) continue;
            int near = rule["near"]?.GetValue<int>() ?? Tail;
            Regex rx;
            try { rx = new Regex(rule["match"].GetValue<string>(), RegexOptions.IgnoreCase | RegexOptions.CultureInvariant); }
            catch { continue; }
            if (lines.Skip(Math.Max(0, lines.Length - near)).Any(l => rx.IsMatch(l)))
                return new Problem(rule["title"].GetValue<string>(),
                    (rule["fix_windows"] ?? rule["fix"] ?? rule["fix_linux"])?.GetValue<string>() ?? "", rule["id"].GetValue<string>());
        }
        var fb = Rules()["fallback"]?[kind] ?? Rules()["fallback"]?["convert"];
        return new Problem(fb?["title"]?.GetValue<string>() ?? "It didn't finish",
            fb?["fix"]?.GetValue<string>() ?? "The Activity box says where it stopped.", "unknown");
    }
}

/// <summary>Keeps the progress bar honest and moving. The converter only reports a few marks (a step starting), so
/// between marks the bar creeps towards the next one at the pace the run has had so far, never past it, and never
/// backwards. It also counts the steps and works out the time so far and a rough time left.</summary>
public sealed class ProgressClock
{
    readonly System.Diagnostics.Stopwatch run = new(), inStep = new();
    int mark, next; double shown; string words;
    int[] marks = Array.Empty<int>();
    public int Step { get; private set; }
    public int Steps { get; set; }
    public bool Running => run.IsRunning;

    /// <summary>marks: where the steps of this kind of job usually start (0-100), so the bar knows how far to creep.</summary>
    public void Start(params int[] knownMarks)
    {
        marks = knownMarks.OrderBy(x => x).ToArray();
        mark = 0; shown = 0; words = null; Step = 0; Steps = 0; next = NextAfter(0);
        run.Restart(); inStep.Restart();
    }
    public void Stop() { run.Stop(); inStep.Stop(); }

    public void Mark(int pct, string w)
    {
        pct = Math.Clamp(pct, 0, 100);
        if (!string.IsNullOrEmpty(w) && w != words && pct >= mark)
        {
            // a new step (the download's own "x% of y MB" lines are the same step)
            bool sameStep = words != null && Stem(w) == Stem(words);
            if (!sameStep) { Step++; if (Steps > 0 && Step > Steps) Steps = Step; }
            words = w;
        }
        if (pct > mark || pct == 100)
        {
            mark = pct; next = NextAfter(pct); inStep.Restart();
            if (pct > shown) shown = pct;
        }
    }
    static string Stem(string w) { int i = w.IndexOf(':'); return i > 0 ? w[..i] : w; }
    int NextAfter(int p) { foreach (int m in marks) if (m > p) return m; return Math.Min(99, p + 5); }

    /// <summary>The bar's value now (call it a few times a second).</summary>
    public double Value
    {
        get
        {
            if (mark >= 100) return 100;
            double el = run.Elapsed.TotalSeconds, t = inStep.Elapsed.TotalSeconds;
            double secPerPct = mark >= 6 && el > 5 ? Math.Clamp((el - t) / mark, 0.3, 30) : 2.4;
            double gap = Math.Max(0, next - mark), d = Math.Max(4, gap * secPerPct);
            double v = mark + gap * 0.92 * (1 - Math.Exp(-1.3 * t / d));
            if (v > shown) shown = v;
            return Math.Min(shown, 99.5);
        }
    }
    public TimeSpan Elapsed => run.Elapsed;

    /// <summary>"about 3 min left", or null until there is enough to go on.</summary>
    public string Left()
    {
        double v = Value, el = run.Elapsed.TotalSeconds;
        if (v >= 100) return null;
        if (v < 8 || el < 15) return "working out how long";
        double left = el * (100 - v) / v;
        if (left < 50) return "less than a minute left";
        int m = (int)Math.Round(left / 60);
        return m <= 1 ? "about a minute left" : m >= 90 ? $"about {Math.Round(m / 60.0)} hours left" : $"about {m} min left";
    }

    public static string Span(TimeSpan t) =>
        t.TotalSeconds < 60 ? $"{(int)t.TotalSeconds} s" : t.TotalMinutes < 60 ? $"{(int)t.TotalMinutes} min {t.Seconds} s" : $"{(int)t.TotalHours} h {t.Minutes} min";
}

/// <summary>The green bar on the app's taskbar button, so the conversion can be watched with the window minimised.</summary>
static class Taskbar
{
    [ComImport, Guid("ea1afb91-9e28-4b86-90e9-9e9f8a5eefaf"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    interface ITaskbarList3
    {
        void HrInit(); void AddTab(IntPtr h); void DeleteTab(IntPtr h); void ActivateTab(IntPtr h); void SetActiveAlt(IntPtr h);
        void MarkFullscreenWindow(IntPtr h, [MarshalAs(UnmanagedType.Bool)] bool full);
        void SetProgressValue(IntPtr h, ulong done, ulong total);
        void SetProgressState(IntPtr h, int state);
    }
    [ComImport, Guid("56fdf344-fd6d-11d0-958a-006097c9a090"), ClassInterface(ClassInterfaceType.None)] class TaskbarList { }
    public const int Off = 0, Indeterminate = 1, Normal = 2, Error = 4;
    static ITaskbarList3 tb; static bool broken;

    public static void Set(IntPtr h, int state, double pct = 0)
    {
        if (broken || h == IntPtr.Zero) return;
        try
        {
            if (tb == null) { tb = (ITaskbarList3)new TaskbarList(); tb.HrInit(); }
            tb.SetProgressState(h, state);
            if (state is Normal or Error) tb.SetProgressValue(h, (ulong)Math.Clamp(pct * 10, 0, 1000), 1000);
        }
        catch { broken = true; }   // no taskbar (a server, a remote session): the window's own bar is enough
    }
}
