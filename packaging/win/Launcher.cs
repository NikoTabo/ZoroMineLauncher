// Однофайловый загрузчик Zoro Mod Downloader.
//
// Собирается из build.gradle задачей portableExe:
//   csc /target:winexe /win32icon:MainIcon.ico /resource:payload.zip,ZoroPayload.zip Launcher.cs
//
// Внутри exe лежит образ приложения, собранный jpackage (лаунчер + встроенная Java 21).
// При первом запуске загрузчик распаковывает его в %LOCALAPPDATA%\ZoroModDownloader\<версия>
// и запускает внутренний ZoroModDownloader.exe. При следующих запусках распаковка не нужна:
// наличие файла-маркера .ready означает, что каталог готов.
//
// Токены @VERSION@ и @BUILD@ подставляет Gradle при копировании исходника в build/.

using System;
using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Text;
using System.Threading;
using System.Windows.Forms;

internal static class Launcher
{
    private const string AppName = "ZoroModDownloader";
    private const string AppVersion = "@VERSION@";
    /// <summary>Отпечаток содержимого образа: по нему видно, что сборка изменилась.</summary>
    private const string AppBuild = "@BUILD@";
    private const string PayloadResource = "ZoroPayload.zip";
    private const string ReadyMarker = ".ready";

    [STAThread]
    private static int Main(string[] args)
    {
        try
        {
            string target = Path.Combine(
                Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
                AppName,
                AppVersion);
            string exe = Path.Combine(target, AppName + ".exe");

            EnsureExtracted(target, exe);
            Start(exe, target, args);
            return 0;
        }
        catch (Exception error)
        {
            string hint = error is IOException || error is UnauthorizedAccessException
                ? Environment.NewLine + Environment.NewLine +
                  "Закройте все запущенные окна Zoro Mod Downloader и запустите файл снова."
                : string.Empty;
            MessageBox.Show(
                "Не удалось запустить Zoro Mod Downloader." + Environment.NewLine + Environment.NewLine +
                error.Message + hint,
                AppName,
                MessageBoxButtons.OK,
                MessageBoxIcon.Error);
            return 1;
        }
    }

    /// <summary>Распаковывает образ приложения, если он ещё не распакован для этой версии.</summary>
    private static void EnsureExtracted(string target, string exe)
    {
        if (IsReady(target, exe))
        {
            return;
        }

        // Два одновременных запуска не должны распаковывать один и тот же каталог.
        using (Mutex gate = new Mutex(false, AppName + ".bootstrap"))
        {
            if (!gate.WaitOne(TimeSpan.FromSeconds(60)))
            {
                throw new TimeoutException(
                    "Другой экземпляр программы уже распаковывает файлы. Запустите её ещё раз через минуту.");
            }

            try
            {
                if (!IsReady(target, exe))
                {
                    Extract(target);
                }
            }
            finally
            {
                gate.ReleaseMutex();
            }
        }
    }

    private static bool IsReady(string target, string exe)
    {
        try
        {
            string marker = Path.Combine(target, ReadyMarker);
            return File.Exists(exe)
                    && File.Exists(marker)
                    && File.ReadAllText(marker).Trim() == AppBuild;
        }
        catch (IOException)
        {
            return false;
        }
        catch (UnauthorizedAccessException)
        {
            return false;
        }
    }

    private static void Extract(string target)
    {
        // Каталог мог остаться от прерванной распаковки — начинаем с чистого листа.
        if (Directory.Exists(target))
        {
            Directory.Delete(target, true);
        }
        Directory.CreateDirectory(target);

        string root = Path.GetFullPath(target + Path.DirectorySeparatorChar);
        Assembly self = Assembly.GetExecutingAssembly();
        using (Stream payload = self.GetManifestResourceStream(PayloadResource))
        {
            if (payload == null)
            {
                throw new InvalidOperationException(
                    "В файле программы нет встроенного архива — он повреждён, скачайте заново.");
            }

            using (ZipArchive archive = new ZipArchive(payload, ZipArchiveMode.Read))
            {
                foreach (ZipArchiveEntry entry in archive.Entries)
                {
                    if (entry.Name.Length == 0)
                    {
                        continue; // запись каталога
                    }

                    string destination = Path.GetFullPath(Path.Combine(target, entry.FullName));
                    if (!destination.StartsWith(root, StringComparison.OrdinalIgnoreCase))
                    {
                        throw new IOException("Некорректный путь в архиве: " + entry.FullName);
                    }

                    Directory.CreateDirectory(Path.GetDirectoryName(destination));
                    using (Stream source = entry.Open())
                    using (FileStream file = new FileStream(destination, FileMode.Create, FileAccess.Write, FileShare.None))
                    {
                        source.CopyTo(file);
                    }
                }
            }
        }

        // Маркер пишется последним: если распаковка прервалась, следующий запуск начнёт заново.
        File.WriteAllText(Path.Combine(target, ReadyMarker), AppBuild, new UTF8Encoding(false));
    }

    private static void Start(string exe, string workingDirectory, string[] args)
    {
        ProcessStartInfo start = new ProcessStartInfo();
        start.FileName = exe;
        start.WorkingDirectory = workingDirectory;
        start.Arguments = JoinArguments(args);
        start.UseShellExecute = false;
        Process.Start(start);
    }

    /// <summary>Собирает одну строку аргументов, экранируя элементы с пробелами и кавычками.</summary>
    private static string JoinArguments(string[] args)
    {
        StringBuilder result = new StringBuilder();
        foreach (string argument in args)
        {
            if (result.Length > 0)
            {
                result.Append(' ');
            }
            result.Append(Quote(argument));
        }
        return result.ToString();
    }

    private static string Quote(string argument)
    {
        if (argument.Length > 0 && argument.IndexOfAny(new[] { ' ', '\t', '"' }) < 0)
        {
            return argument;
        }

        StringBuilder quoted = new StringBuilder("\"");
        int backslashes = 0;
        foreach (char symbol in argument)
        {
            if (symbol == '\\')
            {
                backslashes++;
                continue;
            }
            if (symbol == '"')
            {
                quoted.Append('\\', backslashes * 2 + 1);
                quoted.Append('"');
                backslashes = 0;
                continue;
            }
            quoted.Append('\\', backslashes);
            backslashes = 0;
            quoted.Append(symbol);
        }
        quoted.Append('\\', backslashes * 2);
        quoted.Append('"');
        return quoted.ToString();
    }
}
