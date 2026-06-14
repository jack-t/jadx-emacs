;;; jadx-server.el --- Process management and JSON-RPC protocol -*- lexical-binding: t; -*-

;; Copyright (C) 2026 jadx-emacs contributors
;; Author: jadx-emacs

;; This file is not part of GNU Emacs.

;;; Commentary:

;; Manages the jadx-server subprocess and implements the JSON-RPC protocol
;; for communication. Provides async request/response with callback dispatch.

;;; Code:

(require 'json)

(defvar jadx-server--process nil
  "The jadx-server process object.")

(defvar jadx-server--request-id 0
  "Counter for generating unique request IDs.")

(defvar jadx-server--callbacks (make-hash-table :test 'eql)
  "Hash table mapping request IDs to response callbacks.")

(defvar jadx-server--notifications ()
  "List of (event-type . handler-fn) pairs for progress notifications.")

(defvar jadx-server--input-buffer ""
  "Accumulator for partial input lines from the server.")

(defun jadx-server-start ()
  "Start the jadx-server subprocess if not already running."
  (unless jadx-server--process
    (let ((jar-path (expand-file-name jadx-server-jar-path)))
      (unless (file-exists-p jar-path)
        (user-error "jadx-server JAR not found: %s" jar-path))
      (setq jadx-server--process
            (make-process
             :name "jadx-server"
             :buffer "*jadx-server*"
             :command `("java"
                        ,@jadx-server-jvm-args
                        "-jar" ,jar-path)
             :filter #'jadx-server--filter
             :sentinel #'jadx-server--sentinel
             :noquery t
	     :stderr (get-buffer-create "*jadx-server-stderr*")))
      (message "jadx-server started"))))

(defun jadx-server-stop ()
  "Stop the jadx-server subprocess and close all jadx buffers."
  (when jadx-server--process
    (delete-process jadx-server--process)
    (setq jadx-server--process nil
          jadx-server--callbacks (make-hash-table :test 'eql)))
  ;; Kill all jadx-mode buffers
  (dolist (buffer (buffer-list))
    (with-current-buffer buffer
      (when (eq major-mode 'jadx-mode)
        (kill-buffer))))
  (message "jadx-server stopped"))

(defun jadx-server--filter (process output)
  "Process filter for jadx-server output.

Accumulates lines and parses complete JSON objects."
  (setq jadx-server--input-buffer
        (concat jadx-server--input-buffer output))
  (let ((lines (split-string jadx-server--input-buffer "\n")))
    ;; Process all complete lines except the last (which may be incomplete)
    (dolist (line (butlast lines))
      (unless (string-empty-p line)
        (jadx-server--handle-message line)))
    ;; Keep the incomplete last line in the buffer
    (setq jadx-server--input-buffer (car (last lines)))))

(defun jadx-server--handle-message (json-line)
  "Handle a single JSON-RPC message from the server."
  ;;(condition-case err
      (let* ((msg (json-parse-string json-line :object-type 'plist
                                               :array-type 'list))
             (id (plist-get msg :id))
             (notification (plist-get msg :notification))
             (params (plist-get msg :params))
	     (err (plist-get msg :error)))
	(if err
	    (error "jadx-server: error from server: %s" (plist-get err :code)))
        (if notification
            ;; Handle notification (no id)
            (jadx-server--handle-notification notification params)
          ;; Handle response
          (jadx-server--handle-response id params)))
;;    (error
     ;;(message "jadx-server: handle message: %s" err)))
)

(defun jadx-server--handle-response (id params)
  "Dispatch a response to its callback."
  (let ((callback (gethash id jadx-server--callbacks)))
    (remhash id jadx-server--callbacks)
    (if callback
        (funcall callback params)
      (message "jadx-server: unexpected response id %s" id))))

(defun jadx-server--handle-notification (notification params)
  "Handle a notification from the server."
  (dolist (handler-pair jadx-server--notifications)
    (when (string= (car handler-pair) notification)
      (funcall (cdr handler-pair) params))))

(defun jadx-server--sentinel (process event)
  "Sentinel for jadx-server process."
  (message "jadx-server process: %s" event)
  (when (and (not (process-live-p process))
             (eq process jadx-server--process))
    (setq jadx-server--process nil)))

(defun jadx-server--next-id ()
  "Generate the next request ID."
  (cl-incf jadx-server--request-id))

(defun jadx-server--send-request (method params callback)
  "Send a JSON-RPC request to the server.

METHOD is the RPC method name.
PARAMS is a plist of parameters.
CALLBACK is a function called with the response (also a plist)."
  (unless jadx-server--process
    (error "jadx-server not running"))
  (let ((id (jadx-server--next-id)))
    (puthash id callback jadx-server--callbacks)
    (let ((request (list :id id :method method :params params)))
      (process-send-string jadx-server--process
                          (concat (json-encode request) "\n")))))

;;; Public API

(defun jadx-server-open (apk-path callback)
  "Open an APK file on the server.

APK-PATH is the absolute path to the APK file.
CALLBACK is called with a plist containing :classCount or :error."
  (jadx-server--send-request "open"
                            (list :apk apk-path)
                            callback))

(defun jadx-server-list-classes (apk-path callback)
  "Get the list of classes in an APK.

APK-PATH is the absolute path to the APK file.
CALLBACK is called with a plist containing :classes (a list of class descriptors)."
  (jadx-server--send-request "classList"
                            (list :apk apk-path)
                            callback))

(defun jadx-server-decompile (apk-path class-name callback)
  "Decompile a single class.

APK-PATH is the absolute path to the APK file.
CLASS-NAME is the fully-qualified class name.
CALLBACK is called with a plist containing :code and :annotations."
  (jadx-server--send-request "decompile"
                            (list :apk apk-path :className class-name)
                            callback))

(defun jadx-server-rename (apk-path old-name new-name node-type callback)
  "Rename a symbol (class, method, or field).

APK-PATH is the absolute path to the APK file.
OLD-NAME is the original raw name.
NEW-NAME is the new alias name.
NODE-TYPE is one of 'class', 'method', 'field'.
CALLBACK is called with a plist containing :affectedClasses."
  (jadx-server--send-request "rename"
                            (list :apk apk-path
                                  :oldName old-name
                                  :newName new-name
                                  :nodeType node-type)
                            callback))

(defun jadx-server-close (apk-path callback)
  "Close an APK on the server.

APK-PATH is the absolute path to the APK file.
CALLBACK is called with an empty plist on success."
  (jadx-server--send-request "close"
                            (list :apk apk-path)
                            callback))

(defun jadx-server-subscribe (notification handler)
  "Subscribe to progress notifications from the server.

NOTIFICATION is the notification type (e.g., 'progress').
HANDLER is a function called with the notification params."
  (add-to-list 'jadx-server--notifications
               (cons notification handler)))

(provide 'jadx-server)
;;; jadx-server.el ends here
