;;; jadx-status.el --- Progress and status buffer -*- lexical-binding: t; -*-

;; Copyright (C) 2026 jadx-emacs contributors
;; Author: jadx-emacs

;; This file is not part of GNU Emacs.

;;; Commentary:

;; Provides a status buffer that displays progress during long-running
;; operations like APK loading and class decompilation.

;;; Code:

(require 'jadx-server)

(defvar jadx-status--buffer-name "*jadx-status*"
  "Name of the jadx status buffer.")

(defvar jadx-status--log ()
  "List of log entries (strings) showing completed operations.")

(defvar jadx-status--current-operation nil
  "Current operation info (plist with :phase, :done, :total).")

(defun jadx-status-initialize ()
  "Initialize the status buffer and subscribe to notifications."
  (jadx-server-subscribe "progress"
                        #'jadx-status--handle-progress))

(defun jadx-status--handle-progress (params)
  "Handle a progress notification from the server."
  (let ((phase (plist-get params :phase))
        (done (plist-get params :done))
        (total (plist-get params :total)))
    (setq jadx-status--current-operation
          (list :phase phase :done done :total total))
    (jadx-status--update)))

(defun jadx-status--update ()
  "Update the status buffer display."
  (let ((buf (get-buffer-create jadx-status--buffer-name)))
    (with-current-buffer buf
      (let ((inhibit-read-only t))
        (erase-buffer)
        (if jadx-status--current-operation
            (let ((phase (plist-get jadx-status--current-operation :phase))
                  (done (plist-get jadx-status--current-operation :done))
                  (total (plist-get jadx-status--current-operation :total)))
              (insert (format "Current operation: %s\n" phase))
              (insert (format "Progress: %d/%d\n" done total))
              (insert (jadx-status--progress-bar done total) "\n\n")
              (insert "Log:\n")
              (dolist (entry (reverse jadx-status--log))
                (insert (format "  %s\n" entry))))
          (insert "Idle.\n"))))))

(defun jadx-status--progress-bar (done total)
  "Generate a progress bar string."
  (let* ((width 40)
         (filled (if (> total 0)
                    (round (* width (/ (float done) total)))
                  0))
         (empty (- width filled))
         (percent (if (> total 0)
                     (round (* 100 (/ (float done) total)))
                   0)))
    (format "[%s%s] %d%%"
            (make-string filled ?=)
            (make-string empty ?\s)
            percent)))

(provide 'jadx-status)
;;; jadx-status.el ends here
