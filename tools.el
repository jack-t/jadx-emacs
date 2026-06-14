(evil-define-key 'normal 'global (ldr "t") (lambda ()
					     (interactive)
					     (shell-command "./test.bash")))
