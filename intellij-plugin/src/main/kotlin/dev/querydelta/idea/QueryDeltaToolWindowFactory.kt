package dev.querydelta.idea

import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.components.JBLabel
import com.intellij.ui.content.ContentFactory
import com.intellij.util.ui.JBUI
import dev.querydelta.core.LogInputLimit

class QueryDeltaToolWindowFactory : ToolWindowFactory {
    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val message = JBLabel(
            "QueryDelta · Development build · Input limit: ${LogInputLimit.maxMiB} MiB per log"
        ).apply {
            border = JBUI.Borders.empty(12)
        }
        toolWindow.contentManager.addContent(ContentFactory.getInstance().createContent(message, "", false))
    }
}
