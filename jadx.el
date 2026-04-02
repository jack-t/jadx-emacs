;;; jadx.el --- Interactive Java decompiler for Emacs -*- lexical-binding: t; -*-

;; Copyright (C) 2026 jadx-emacs contributors
;; Author: jadx-emacs
;; Version: 0.1.0
;; Keywords: java decompile reverse-engineering

;; This file is not part of GNU Emacs.

;;; Commentary:

;; jadx.el provides interactive decompilation of Java/Android APKs using the
;; jadx decompiler via a background Java server. Open APKs, browse class trees,
;; view decompiled source, and rename symbols interactively.

;;; Code:

(require 'jadx-server)
(require 'jadx-nav)
(require 'jadx-status)

(defgroup jadx nil
  "Interactive Java decompiler for Emacs."
  :prefix "jadx-"
  :group 'tools)

(defcustom jadx-server-jar-path
  (expand-file-name "server/build/libs/jadx-server-all.jar"
                    (file-name-directory load-file-name))
  "Path to the jadx-server JAR file."
  :type 'file
  :group 'jadx)

(defcustom jadx-server-jvm-args '("-Xmx4g")
  "JVM arguments passed to the jadx-server process."
  :type '(repeat string)
  :group 'jadx)

;;;###autoload
(defun jadx-open (apk-path)
  "Open an APK file and display the class tree.

APK-PATH is the path to the APK or DEX file to decompile."
  (interactive "fOpen APK: ")
  (setq apk-path (expand-file-name apk-path))
  (unless (file-exists-p apk-path)
    (user-error "File does not exist: %s" apk-path))
  (jadx-server-start)
  (jadx-server-open apk-path
    (lambda (result)
      (if (plist-get result :error)
          (message "Error opening APK: %s" (plist-get result :error))
        (message "APK opened successfully (%s classes)"
                 (plist-get result :classCount))
        (jadx-nav-show apk-path)))))

;;;###autoload
(defun jadx-quit ()
  "Close all jadx buffers and stop the server."
  (interactive)
  (jadx-server-stop))

(provide 'jadx)
;;; jadx.el ends here
